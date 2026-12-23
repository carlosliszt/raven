/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.sample;

import io.github.carlosliszt.raven.sample.RavenClient.Registered;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Publishes orders to three receivers, takes one of them down for a while and checks that nothing was lost.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
public final class Demo {

    private static final int SECONDS = 24;
    private static final int PER_SECOND = 12;
    private static final int DOWN_AT = 6;
    private static final int UP_AT = 16;
    private static final int WAIT_SECONDS = 120;
    private static final String[] TYPES = {"order.created", "order.paid", "order.shipped"};

    private Demo() {
    }

    public static void main(String[] args) throws Exception {
        String url = args.length > 0 ? args[0] : "http://127.0.0.1:8080";
        String host = args.length > 1 ? args[1] : "127.0.0.1";
        RavenClient raven = new RavenClient(url, System.getenv().getOrDefault("RAVEN_API_KEY", ""));

        Map<String, Receiver> receivers = new LinkedHashMap<>();
        List<String> endpoints = new ArrayList<>();
        try {
            for (String name : List.of("billing", "shipping", "analytics")) {
                Receiver receiver = new Receiver();
                receivers.put(name, receiver);
                Registered registered = raven.register(name, "http://" + host + ":" + receiver.port());
                receiver.setSecret(registered.secret());
                endpoints.add(registered.id());
            }
            Set<String> published = publish(raven, receivers.get("shipping"));
            System.out.println("Waiting for the remaining deliveries");
            for (int i = 0; i < WAIT_SECONDS && raven.pending(endpoints) > 0; i++) Thread.sleep(1000);
            if (!report(published, receivers)) System.exit(1);
        } finally {
            for (String endpoint : endpoints) raven.delete(endpoint);
            receivers.values().forEach(Receiver::close);
        }
    }

    private static Set<String> publish(RavenClient raven, Receiver unstable) throws Exception {
        Set<String> published = new HashSet<>();
        for (int i = 0; i < SECONDS * PER_SECOND; i++) {
            if (i == DOWN_AT * PER_SECOND) {
                System.out.println("shipping is down");
                unstable.setDown(true);
            } else if (i == UP_AT * PER_SECOND) {
                System.out.println("shipping is back");
                unstable.setDown(false);
            }
            String key = UUID.randomUUID().toString(), data = "{\"order\":" + (1000 + i) + "}";
            String type = TYPES[i % TYPES.length];
            published.add(raven.publish(type, data, key));
            // Same key: as if the first answer had been lost.
            if (i % PER_SECOND == 0) published.add(raven.publish(type, data, key));
            Thread.sleep(1000 / PER_SECOND);
        }
        return published;
    }

    private static boolean report(Set<String> published, Map<String, Receiver> receivers) {
        System.out.println("Published " + published.size() + " messages");
        boolean complete = published.size() == SECONDS * PER_SECOND;
        for (Map.Entry<String, Receiver> entry : receivers.entrySet()) {
            Receiver receiver = entry.getValue();
            Set<String> missing = new HashSet<>(published);
            missing.removeAll(receiver.messages());
            System.out.printf("%-10s received %d, missing %d, repeated %d, bad signature %d%n", entry.getKey(),
                    receiver.messages().size(), missing.size(), receiver.repeated(), receiver.rejected());
            complete &= missing.isEmpty() && receiver.rejected() == 0;
        }
        return complete;
    }
}
