package io.github.carlosliszt.raven.store;

import java.time.Instant;
import java.util.List;

/**
 * @param events message types it receives; empty for all
 * @param paused whether it is being probed after failing repeatedly
 */
public record Endpoint(String id, String url, String description, List<String> events, boolean enabled, boolean paused,
                       int failures, int pending, int failed, Instant createdAt) {
}
