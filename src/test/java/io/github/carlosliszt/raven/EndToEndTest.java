/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven;

import com.sun.net.httpserver.HttpServer;
import io.github.carlosliszt.raven.sample.Receiver;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

import java.io.File;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs the whole application: outages, crashes, two instances and invalid requests.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
class EndToEndTest {

    private static final Duration LIMIT = Duration.ofSeconds(40);

    private final HttpClient http = HttpClient.newHttpClient();
    private final List<ConfigurableApplicationContext> running = new ArrayList<>();
    private final List<Process> processes = new ArrayList<>();
    private final List<Receiver> receivers = new ArrayList<>();
    private final String database = TestDatabase.create();
    private String url;

    @AfterEach
    void tearDown() {
        running.forEach(ConfigurableApplicationContext::close);
        processes.forEach(Process::destroyForcibly);
        receivers.forEach(Receiver::close);
    }

    @Test
    void deliversSignedMessagesThroughAnOutage() throws Exception {
        start();
        Receiver receiver = receiver();
        Set<String> published = new HashSet<>(publish(20));
        await(() -> receiver.messages().equals(published));

        receiver.setDown(true);
        published.addAll(publish(30));
        await(() -> call("GET", "/api/endpoints", "").body().contains("\"paused\":true"));
        receiver.setDown(false);
        await(() -> receiver.messages().equals(published));
        await(() -> call("GET", "/api/endpoints", "").body().contains("\"pending\":0"));
        assertEquals(0, receiver.repeated());
        assertEquals(0, receiver.rejected());
        assertTrue(call("GET", "/actuator/prometheus", "").body().contains("raven_attempts_seconds_count{outcome=\"failure\"}"));
    }

    @Test
    void losesNothingWhenKilled() throws Exception {
        Process first = startProcess();
        Receiver receiver = receiver();
        Set<String> published = new HashSet<>(publish(200));
        await(() -> receiver.messages().size() > 20);
        first.destroyForcibly().waitFor();
        int before = receiver.messages().size();
        assertTrue(before < 200, "killed too late");

        startProcess();
        await(() -> receiver.messages().equals(published));
    }

    @Test
    void twoInstancesShareTheQueue() throws Exception {
        start();
        start();
        Receiver receiver = receiver();
        Set<String> published = new HashSet<>(publish(150));
        await(() -> receiver.messages().equals(published));
        await(() -> call("GET", "/api/endpoints", "").body().contains("\"pending\":0"));
        assertEquals(0, receiver.repeated());
    }

    @Test
    void theSameKeyPublishesOnce() throws Exception {
        start();
        Receiver receiver = receiver();
        ExecutorService clients = Executors.newFixedThreadPool(8);
        Callable<String> publish = () -> field(message("{\"n\":1}", "key-1").body(), "id");
        Set<String> ids = new HashSet<>();
        for (Future<String> id : clients.invokeAll(Collections.nCopies(20, publish))) ids.add(id.get());
        clients.shutdown();
        assertEquals(1, ids.size());
        assertEquals(200, message("{\"n\":1}", "key-1").statusCode());
        assertEquals(409, message("{\"n\":2}", "key-1").statusCode());
        await(() -> receiver.messages().equals(ids));
        assertEquals(0, receiver.repeated());
    }

    @Test
    void anEndpointThatNeverFinishesAnsweringTimesOut() throws Exception {
        start();
        HttpServer endless = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        endless.setExecutor(Executors.newCachedThreadPool());
        endless.createContext("/", exchange -> {
            exchange.sendResponseHeaders(200, 0);
            try {
                while (true) {
                    exchange.getResponseBody().write('.');
                    exchange.getResponseBody().flush();
                    Thread.sleep(50);
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
        });
        endless.start();
        try {
            endpoint("http://127.0.0.1:" + endless.getAddress().getPort());
            String id = publish(1).get(0);
            await(() -> call("GET", "/api/messages/" + id, "").body().contains("Timed out"));
        } finally {
            endless.stop(0);
        }
    }

    @Test
    void rejectsInvalidRequests() throws Exception {
        start("--raven.allow-private-addresses=false", "--raven.max-payload=1KB");
        for (String target : List.of("http://127.0.0.1:1", "http://localhost", "http://169.254.169.254/x", "ftp://1.1.1.1",
                "http://user@1.1.1.1", "nothing")) {
            assertEquals(400, call("POST", "/api/endpoints", "{\"url\":\"" + target + "\"}").statusCode(), target);
        }
        assertEquals(201, call("POST", "/api/endpoints", "{\"url\":\"https://1.1.1.1/hook\"}").statusCode());
        assertEquals(400, call("POST", "/api/messages", "{\"data\":1}").statusCode());
        assertEquals(413, message("\"" + "x".repeat(2000) + "\"", null).statusCode());
        assertEquals(404, call("GET", "/api/messages/unknown", "").statusCode());
        assertEquals(404, call("POST", "/api/endpoints/unknown/retry", "").statusCode());
    }

    @Test
    void theApiIsProtectedByItsKey() throws Exception {
        start("--raven.api-key=secret");
        for (String path : List.of("/api/status", "/api/endpoints", "/actuator/prometheus", "/actuator")) {
            assertEquals(401, call("GET", path, "").statusCode(), path);
        }
        assertEquals(200, call("GET", "/actuator/health", "").statusCode());
        assertEquals(200, call("GET", "/index.html", "").statusCode());
        HttpRequest request = HttpRequest.newBuilder(URI.create(url + "/api/status")).header("Authorization", "Bearer secret").build();
        assertEquals(200, http.send(request, BodyHandlers.ofString()).statusCode());
        assertThrows(Exception.class, () -> start("--server.address=0.0.0.0"));
    }

    private void start(String... extra) {
        List<String> arguments = arguments(0);
        for (String argument : extra) {
            arguments.removeIf(other -> other.startsWith(argument.substring(0, argument.indexOf('=') + 1)));
            arguments.add(argument);
        }
        ConfigurableApplicationContext context = SpringApplication.run(RavenApplication.class, arguments.toArray(String[]::new));
        running.add(context);
        url = "http://127.0.0.1:" + context.getEnvironment().getProperty("local.server.port");
    }

    private Process startProcess() throws Exception {
        int port;
        try (ServerSocket socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        }
        List<String> command = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-cp", System.getProperty("java.class.path"), RavenApplication.class.getName()));
        command.addAll(arguments(port));
        Process process = new ProcessBuilder(command).redirectErrorStream(true)
                .redirectOutput(new File("build/raven-" + port + ".log")).start();
        processes.add(process);
        url = "http://127.0.0.1:" + port;
        await(() -> {
            try {
                return call("GET", "/actuator/health", "").statusCode() == 200;
            } catch (IOException exception) {
                return false;
            }
        });
        return process;
    }

    private List<String> arguments(int port) {
        return new ArrayList<>(List.of("--server.port=" + port, "--spring.datasource.url=" + database,
                "--raven.allow-private-addresses=true", "--raven.base-delay=100ms", "--raven.max-pause=300ms",
                "--raven.timeout=1s", "--raven.poll-interval=100ms"));
    }

    private Receiver receiver() throws Exception {
        Receiver receiver = new Receiver();
        receivers.add(receiver);
        receiver.setSecret(endpoint("http://127.0.0.1:" + receiver.port()));
        return receiver;
    }

    private String endpoint(String target) throws Exception {
        HttpResponse<String> response = call("POST", "/api/endpoints", "{\"url\":\"" + target + "\"}");
        assertEquals(201, response.statusCode(), response.body());
        return field(response.body(), "secret");
    }

    private List<String> publish(int amount) throws Exception {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < amount; i++) {
            HttpResponse<String> response = message("{\"text\":\"ação ☾\",\"n\":" + i + "}", null);
            assertEquals(202, response.statusCode(), response.body());
            ids.add(field(response.body(), "id"));
        }
        return ids;
    }

    private HttpResponse<String> message(String data, String key) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(url + "/api/messages"))
                .header("Content-Type", "application/json")
                .POST(BodyPublishers.ofString("{\"type\":\"test\",\"data\":" + data + "}"));
        if (key != null) request.header("Idempotency-Key", key);
        return http.send(request.build(), BodyHandlers.ofString());
    }

    private HttpResponse<String> call(String method, String path, String body) throws IOException, InterruptedException {
        return http.send(HttpRequest.newBuilder(URI.create(url + path)).header("Content-Type", "application/json")
                .method(method, BodyPublishers.ofString(body)).build(), BodyHandlers.ofString());
    }

    private static String field(String json, String name) {
        Matcher matcher = Pattern.compile("\"" + name + "\":\"([^\"]+)\"").matcher(json);
        assertTrue(matcher.find(), json);
        return matcher.group(1);
    }

    private static void await(Callable<Boolean> condition) throws Exception {
        long end = System.nanoTime() + LIMIT.toNanos();
        while (!condition.call()) {
            assertTrue(System.nanoTime() < end, "Timed out waiting");
            Thread.sleep(50);
        }
    }
}
