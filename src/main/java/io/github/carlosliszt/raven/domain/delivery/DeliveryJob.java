package io.github.carlosliszt.raven.domain.delivery;

import java.time.Instant;

/**
 * A claimed delivery.
 *
 * @param attempt number of this attempt, which also tells a claim from the ones that came before it
 */
public record DeliveryJob(long deliveryId, int attempt, int attemptLimit, String endpointId, String url, String secret,
                          String messageId, String body, Instant createdAt) {

    public boolean isLastAttempt() {
        return attempt >= attemptLimit;
    }
}
