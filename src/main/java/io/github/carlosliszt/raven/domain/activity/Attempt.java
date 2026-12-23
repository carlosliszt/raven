package io.github.carlosliszt.raven.domain.activity;

import java.time.Instant;

/**
 * @param error {@code null} if it was delivered
 */
public record Attempt(Instant at, String type, String endpointId, int number, long durationMs, String error) {
}
