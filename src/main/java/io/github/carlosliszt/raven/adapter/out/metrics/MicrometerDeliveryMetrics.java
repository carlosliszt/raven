/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.adapter.out.metrics;

import io.github.carlosliszt.raven.application.port.out.DeliveryMetrics;
import io.github.carlosliszt.raven.domain.delivery.DeliveryResult;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Publishes the metrics through Micrometer.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
@Component
class MicrometerDeliveryMetrics implements DeliveryMetrics {

    private final Timer successes;
    private final Timer failures;
    private final Timer latency;
    private final AtomicLong pending;
    private final AtomicLong failed;

    MicrometerDeliveryMetrics(MeterRegistry registry) {
        successes = registry.timer("raven.attempts", "outcome", "success");
        failures = registry.timer("raven.attempts", "outcome", "failure");
        latency = Timer.builder("raven.delivery.latency")
                .description("Time from a message being accepted to its delivery")
                .publishPercentileHistogram()
                .maximumExpectedValue(Duration.ofHours(6))
                .register(registry);
        pending = registry.gauge("raven.deliveries.pending", new AtomicLong());
        failed = registry.gauge("raven.deliveries.failed", new AtomicLong());
    }

    @Override
    public void attempted(DeliveryResult result) {
        (result.success() ? successes : failures).record(result.duration());
    }

    @Override
    public void delivered(Duration time) {
        latency.record(time);
    }

    @Override
    public void backlog(long pending, long failed) {
        this.pending.set(pending);
        this.failed.set(failed);
    }
}
