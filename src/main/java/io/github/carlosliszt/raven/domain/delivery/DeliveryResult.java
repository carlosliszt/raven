package io.github.carlosliszt.raven.domain.delivery;

import java.time.Duration;

/**
 * @param statusCode {@code null} if there was no answer
 * @param error      {@code null} if the delivery worked
 * @param retryAfter wait asked by the endpoint; may be {@code null}
 */
public record DeliveryResult(Integer statusCode, String error, Duration retryAfter, Duration duration) {

    private static final int GONE = 410;

    public boolean success() {
        return error == null;
    }

    /** The endpoint says it no longer wants webhooks. */
    public boolean gone() {
        return statusCode != null && statusCode == GONE;
    }
}
