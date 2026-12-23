/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.domain.delivery;

import java.time.Instant;

/**
 * A message on its way to one endpoint.
 *
 * @author Carlos Miguel
 * @param lastError     {@code null} if the last attempt worked
 * @param nextAttemptAt {@code null} once it is finished
 * @param finishedAt    {@code null} while it is pending
 * @since 1.0.0
 */
public record Delivery(long id, String messageId, String type, String endpointId, DeliveryStatus status, int attempts,
                       String lastError, Instant nextAttemptAt, Instant finishedAt) {
}
