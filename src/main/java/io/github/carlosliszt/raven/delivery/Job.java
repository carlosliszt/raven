package io.github.carlosliszt.raven.delivery;

import java.time.Instant;

/**
 * A claimed delivery.
 *
 * @param attempt number of this attempt, which also tells a claim from the ones that came before it
 */
public record Job(long deliveryId, int attempt, String endpointId, String url, String secret, String messageId,
                  String body, Instant createdAt) {
}
