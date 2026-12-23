/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.application.service;

import io.github.carlosliszt.raven.TestDatabase;
import io.github.carlosliszt.raven.application.port.in.FindMessage;
import io.github.carlosliszt.raven.application.port.in.ManageEndpoints;
import io.github.carlosliszt.raven.application.port.in.PublishMessage;
import io.github.carlosliszt.raven.application.port.in.PublishMessage.Command;
import io.github.carlosliszt.raven.application.port.in.RunMaintenance;
import io.github.carlosliszt.raven.domain.delivery.Delivery;
import io.github.carlosliszt.raven.domain.delivery.DeliveryJob;
import io.github.carlosliszt.raven.domain.delivery.DeliveryResult;
import io.github.carlosliszt.raven.domain.endpoint.EndpointStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.SmartLifecycle;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Queue, leases, limits and pauses, on a real PostgreSQL.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
@SpringBootTest(webEnvironment = WebEnvironment.NONE, properties = {
        "raven.max-per-endpoint=3", "raven.pause-after=3", "raven.max-attempts=4"})
@DirtiesContext
class DeliveryServiceTest {

    private static final DeliveryResult OK = new DeliveryResult(200, null, null, Duration.ofMillis(5));
    private static final DeliveryResult ERROR = new DeliveryResult(500, "HTTP 500", null, Duration.ofMillis(5));

    @Autowired
    private DeliveryService queue;
    @Autowired
    private ManageEndpoints endpoints;
    @Autowired
    private PublishMessage publisher;
    @Autowired
    private FindMessage messages;
    @Autowired
    private RunMaintenance maintenance;
    @Autowired
    @Qualifier("dispatcher")
    private SmartLifecycle dispatcher;
    @Autowired
    private JdbcClient jdbc;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", TestDatabase::create);
    }

    @BeforeEach
    void setUp() {
        dispatcher.stop();
        jdbc.sql("delete from endpoints").update();
        jdbc.sql("delete from messages").update();
    }

    @Test
    void sendsOnlyTheEventsAnEndpointWants() {
        String all = endpoint(), paid = endpoint("order.paid");
        assertEquals(1, publish("order.created"));
        assertEquals(2, publish("order.paid"));
        assertEquals(2, find(all).pending());
        assertEquals(1, find(paid).pending());
    }

    @Test
    void limitsWhatOneEndpointGets() {
        endpoint();
        for (int i = 0; i < 5; i++) publish("a");
        List<DeliveryJob> jobs = queue.claim(10);
        assertEquals(3, jobs.size());
        assertTrue(queue.claim(10).isEmpty());
        queue.complete(jobs.get(0), OK);
        assertEquals(1, queue.claim(10).size());
    }

    @Test
    void endpointsTakeTurns() {
        String first = endpoint(), second = endpoint();
        for (int i = 0; i < 4; i++) publish("a");
        Set<String> served = new HashSet<>();
        served.add(queue.claim(1).get(0).endpointId());
        served.add(queue.claim(1).get(0).endpointId());
        assertEquals(Set.of(first, second), served);
    }

    @Test
    void manyWorkersNeverShareADelivery() throws Exception {
        for (int i = 0; i < 4; i++) endpoint();
        for (int i = 0; i < 100; i++) publish("a");
        Set<Long> delivered = ConcurrentHashMap.newKeySet();
        AtomicInteger repeated = new AtomicInteger(), overLimit = new AtomicInteger();
        ConcurrentHashMap<String, AtomicInteger> running = new ConcurrentHashMap<>();
        ExecutorService workers = Executors.newFixedThreadPool(8);
        List<Future<?>> tasks = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            tasks.add(workers.submit(() -> {
                while (delivered.size() < 400) {
                    for (DeliveryJob job : queue.claim(5)) {
                        AtomicInteger count = running.computeIfAbsent(job.endpointId(), id -> new AtomicInteger());
                        if (count.incrementAndGet() > 3) overLimit.incrementAndGet();
                        if (!delivered.add(job.deliveryId())) repeated.incrementAndGet();
                        count.decrementAndGet();
                        queue.complete(job, OK);
                    }
                }
            }));
        }
        for (Future<?> task : tasks) task.get();
        workers.shutdown();
        assertEquals(0, repeated.get());
        assertEquals(0, overLimit.get());
        assertEquals(400, jdbc.sql("select count(*) from attempts").query(Integer.class).single());
    }

    @Test
    void anExpiredLeaseIsClaimedAgain() {
        String endpoint = endpoint();
        publish("a");
        DeliveryJob lost = queue.claim(1).get(0);
        assertTrue(queue.claim(1).isEmpty());
        expireLeases();
        DeliveryJob again = queue.claim(1).get(0);
        assertEquals(lost.deliveryId(), again.deliveryId());
        assertEquals(2, again.attempt());

        queue.complete(lost, ERROR);
        assertTrue(queue.claim(1).isEmpty(), "a late failure must not release the new claim");
        queue.complete(again, OK);
        assertEquals(0, find(endpoint).pending());
    }

    @Test
    void aLateSuccessCounts() {
        String endpoint = endpoint();
        publish("a");
        DeliveryJob slow = queue.claim(1).get(0);
        expireLeases();
        DeliveryJob again = queue.claim(1).get(0);
        queue.complete(slow, OK);
        queue.complete(again, ERROR);
        assertEquals(0, find(endpoint).pending());
        assertEquals(0, find(endpoint).failed());
    }

    @Test
    void givesUpAtTheLimitAndCanBeRetried() {
        String endpoint = endpoint();
        publish("a");
        for (int i = 1; i <= 4; i++) {
            assertEquals(1, find(endpoint).pending());
            makeEverythingDue();
            queue.complete(queue.claim(1).get(0), ERROR);
        }
        assertEquals(1, find(endpoint).failed());
        Delivery delivery = endpoints.failedDeliveries(endpoint).get(0);
        assertEquals(4, delivery.attempts());
        assertEquals("HTTP 500", delivery.lastError());

        assertEquals(1, endpoints.retryFailed(endpoint));
        makeEverythingDue();
        queue.complete(queue.claim(1).get(0), OK);
        assertEquals(0, find(endpoint).failed());
        assertNull(messages.find(delivery.messageId()).deliveries().get(0).lastError());
    }

    @Test
    void pausesAFailingEndpointAndResumesWhenItAnswers() {
        String endpoint = endpoint();
        for (int i = 0; i < 6; i++) publish("a");
        for (DeliveryJob job : queue.claim(3)) queue.complete(job, ERROR);
        assertTrue(find(endpoint).paused());
        assertTrue(queue.claim(10).isEmpty());

        jdbc.sql("update endpoints set paused_until = now()").update();
        List<DeliveryJob> probe = queue.claim(10);
        assertEquals(1, probe.size());
        queue.complete(probe.get(0), OK);
        assertFalse(find(endpoint).paused());
        assertEquals(3, queue.claim(10).size(), "everything that waited is due again");
    }

    @Test
    void aFailingEndpointDoesNotHoldTheOthers() {
        String broken = endpoint("a"), healthy = endpoint("b");
        for (int i = 0; i < 3; i++) publish("a");
        for (DeliveryJob job : queue.claim(3)) queue.complete(job, ERROR);
        publish("b");
        assertEquals(healthy, queue.claim(10).get(0).endpointId());
        assertEquals(3, find(broken).pending());
    }

    @Test
    void respectsRetryAfter() {
        endpoint();
        publish("a");
        queue.complete(queue.claim(1).get(0), new DeliveryResult(429, "HTTP 429", Duration.ofMinutes(10), Duration.ZERO));
        long wait = jdbc.sql("select extract(epoch from next_attempt_at - now())::int from deliveries")
                .query(Long.class).single();
        assertTrue(wait > 590 && wait <= 600, "waits " + wait);
    }

    @Test
    void goneDisablesTheEndpoint() {
        String endpoint = endpoint();
        publish("a");
        queue.complete(queue.claim(1).get(0), new DeliveryResult(410, "HTTP 410", null, Duration.ZERO));
        assertFalse(find(endpoint).endpoint().enabled());
        assertEquals(0, publish("a"));
    }

    @Test
    void anEndpointCanBeDeletedDuringADelivery() {
        String endpoint = endpoint();
        publish("a");
        DeliveryJob job = queue.claim(1).get(0);
        endpoints.delete(endpoint);
        queue.complete(job, OK);
        assertEquals(0, jdbc.sql("select count(*) from attempts").query(Integer.class).single());
    }

    @Test
    void keepsOldMessagesOnlyWhileTheyArePending() {
        String endpoint = endpoint();
        publish("a");
        publish("a");
        queue.complete(queue.claim(1).get(0), OK);
        jdbc.sql("update messages set created_at = now() - interval '40 days'").update();
        assertEquals(1, maintenance.deleteOldMessages());
        assertEquals(1, find(endpoint).pending());
    }

    private String endpoint(String... events) {
        return endpoints.register("http://1.1.1.1", null, List.of(events)).endpoint().endpoint().id();
    }

    private EndpointStatus find(String id) {
        return endpoints.get(id);
    }

    private int publish(String type) {
        return publisher.publish(new Command(type, "{}", null)).deliveries();
    }

    private void expireLeases() {
        jdbc.sql("update deliveries set lease_until = now() where lease_until is not null").update();
    }

    private void makeEverythingDue() {
        jdbc.sql("update deliveries set next_attempt_at = now()").update();
        jdbc.sql("update endpoints set paused_until = null").update();
    }
}
