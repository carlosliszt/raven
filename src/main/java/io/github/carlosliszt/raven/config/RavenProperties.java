/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;

import java.time.Duration;

/**
 * Settings under {@code raven}.
 *
 * @author Carlos Miguel
 * @param allowPrivateAddresses whether endpoints may point to internal addresses
 * @param workers               deliveries sent at the same time by this instance
 * @param maxPerEndpoint        deliveries sent at the same time to one endpoint, by all instances
 * @param timeout               time an endpoint has to answer
 * @param maxAttempts           attempts before a delivery is given up
 * @param baseDelay             wait after the first failure, doubled after each one
 * @param pauseAfter            failures in a row that pause an endpoint
 * @param maxPause              longest wait between two probes of a paused endpoint
 * @param retention             how long finished messages are kept
 * @since 1.0.0
 */
@ConfigurationProperties("raven")
public record RavenProperties(
        @DefaultValue("") String apiKey,
        @DefaultValue("false") boolean allowPrivateAddresses,
        @DefaultValue("16") int workers,
        @DefaultValue("4") int maxPerEndpoint,
        @DefaultValue("500ms") Duration pollInterval,
        @DefaultValue("10s") Duration timeout,
        @DefaultValue("16") int maxAttempts,
        @DefaultValue("5s") Duration baseDelay,
        @DefaultValue("1h") Duration maxDelay,
        @DefaultValue("5") int pauseAfter,
        @DefaultValue("1m") Duration maxPause,
        @DefaultValue("256KB") DataSize maxPayload,
        @DefaultValue("30d") Duration retention) {

    public RavenProperties {
        if (workers < 1 || maxPerEndpoint < 1 || maxAttempts < 1 || pauseAfter < 1) {
            throw new IllegalArgumentException("workers, max-per-endpoint, max-attempts and pause-after must be positive");
        }
    }
}
