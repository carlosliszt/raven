/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.domain.delivery;

import java.time.Duration;

/**
 * How many times a delivery is tried and how long it waits in between.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
public record RetryPolicy(int maxAttempts, Duration baseDelay, Duration maxDelay) {

    /** The wait asked by the endpoint counts when it is longer, up to the maximum. */
    public Duration delay(DeliveryJob job, DeliveryResult result) {
        Duration delay = Backoff.delay(job.attempt(), baseDelay, maxDelay);
        Duration asked = result.retryAfter();
        if (asked == null || asked.compareTo(delay) <= 0) return delay;
        return asked.compareTo(maxDelay) < 0 ? asked : maxDelay;
    }
}
