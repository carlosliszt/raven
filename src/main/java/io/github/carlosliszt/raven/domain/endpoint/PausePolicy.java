package io.github.carlosliszt.raven.domain.endpoint;

import io.github.carlosliszt.raven.domain.delivery.Backoff;

import java.time.Duration;

/**
 * Pauses an endpoint that keeps failing, then probes it with one delivery at a time.
 *
 * @param pauseAfter     failures in a row that pause it
 * @param maxPause       longest wait between two probes
 * @param maxPerEndpoint deliveries at the same time while it is healthy
 */
public record PausePolicy(int pauseAfter, Duration baseDelay, Duration maxPause, int maxPerEndpoint) {

    public boolean isPaused(int failures) {
        return failures >= pauseAfter;
    }

    public Duration pause(int failures) {
        return isPaused(failures) ? Backoff.delay(failures - pauseAfter + 1, baseDelay, maxPause) : Duration.ZERO;
    }

    public int allowedAtOnce(int failures) {
        return isPaused(failures) ? 1 : maxPerEndpoint;
    }
}
