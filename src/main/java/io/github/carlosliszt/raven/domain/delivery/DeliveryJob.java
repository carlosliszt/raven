/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.domain.delivery;

import java.time.Instant;

/**
 * A claimed delivery.
 *
 * @author Carlos Miguel
 * @param attempt number of this attempt, which also tells a claim from the ones that came before it
 * @since 1.0.0
 */
public record DeliveryJob(long deliveryId, int attempt, int attemptLimit, String endpointId, String url, String secret,
                          String messageId, String body, Instant createdAt) {

    public boolean isLastAttempt() {
        return attempt >= attemptLimit;
    }
}
