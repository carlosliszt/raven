/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven;

import org.springframework.boot.SpringApplication;

/**
 * Runs raven with a temporary database and short waits, for the demo. Started by {@code ./gradlew bootTestRun}.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
public final class LocalRaven {

    private LocalRaven() {
    }

    public static void main(String[] args) {
        System.setProperty("spring.datasource.url", TestDatabase.create());
        System.setProperty("raven.allow-private-addresses", "true");
        System.setProperty("raven.base-delay", "1s");
        System.setProperty("raven.max-pause", "3s");
        SpringApplication.run(RavenApplication.class, args);
    }
}
