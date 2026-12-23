package io.github.carlosliszt.raven.domain.delivery;

import java.time.Instant;

/**
 * @param lastError     {@code null} if the last attempt worked
 * @param nextAttemptAt {@code null} once it is finished
 * @param finishedAt    {@code null} while it is pending
 */
public record Delivery(long id, String messageId, String type, String endpointId, DeliveryStatus status, int attempts,
                       String lastError, Instant nextAttemptAt, Instant finishedAt) {
}
