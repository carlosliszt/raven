/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.sample;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.List;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The calls to the raven API that the demo needs.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
final class RavenClient {

    private static final Pattern PENDING = Pattern.compile("\"pending\":(\\d+)");

    private final HttpClient http = HttpClient.newHttpClient();
    private final String url;
    private final String key;

    record Registered(String id, String secret) {
    }

    RavenClient(String url, String key) {
        this.url = url;
        this.key = key;
    }

    Registered register(String description, String target) throws IOException, InterruptedException {
        String body = call("POST", "/api/endpoints",
                "{\"url\":\"" + target + "\",\"description\":\"" + description + "\"}", null);
        return new Registered(field(body, "id"), field(body, "secret"));
    }

    void delete(String endpoint) throws IOException, InterruptedException {
        call("DELETE", "/api/endpoints/" + endpoint, "", null);
    }

    String publish(String type, String data, String idempotencyKey) throws IOException, InterruptedException {
        return field(call("POST", "/api/messages", "{\"type\":\"" + type + "\",\"data\":" + data + "}", idempotencyKey), "id");
    }

    int pending(List<String> endpoints) throws IOException, InterruptedException {
        int pending = 0;
        for (String endpoint : endpoints) {
            List<MatchResult> found = PENDING.matcher(call("GET", "/api/endpoints/" + endpoint, "", null)).results().toList();
            pending += Integer.parseInt(found.get(0).group(1));
        }
        return pending;
    }

    private String call(String method, String path, String body, String idempotencyKey)
            throws IOException, InterruptedException {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(url + path))
                .header("Content-Type", "application/json")
                .method(method, BodyPublishers.ofString(body));
        if (!key.isEmpty()) request.header("Authorization", "Bearer " + key);
        if (idempotencyKey != null) request.header("Idempotency-Key", idempotencyKey);
        HttpResponse<String> response = http.send(request.build(), BodyHandlers.ofString());
        if (response.statusCode() / 100 != 2) {
            throw new IOException(method + " " + path + ": HTTP " + response.statusCode() + " " + response.body());
        }
        return response.body();
    }

    private static String field(String json, String name) {
        Matcher matcher = Pattern.compile("\"" + name + "\":\"([^\"]+)\"").matcher(json);
        if (!matcher.find()) throw new IllegalStateException("No " + name + " in " + json);
        return matcher.group(1);
    }
}
