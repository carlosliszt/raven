/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.domain.endpoint;

import io.github.carlosliszt.raven.domain.Ids;
import io.github.carlosliszt.raven.domain.InvalidRequestException;

import java.time.Instant;
import java.util.List;

/**
 * An address that receives messages.
 *
 * @author Carlos Miguel
 * @param events   message types it receives; empty for all
 * @param failures failures in a row
 * @since 1.0.0
 */
public record Endpoint(String id, String url, String description, List<String> events, boolean enabled, int failures,
                       Instant createdAt) {

    /**
     * @param description may be {@code null}
     * @param events      may be {@code null}
     */
    public static Endpoint create(EndpointUrl url, String description, List<String> events, Instant now) {
        List<String> wanted = events == null ? List.of() : events;
        if (wanted.stream().anyMatch(event -> event == null || event.isBlank())) {
            throw new InvalidRequestException("events can't be blank");
        }
        return new Endpoint(Ids.create("ep"), url.text(), description == null ? "" : description, List.copyOf(wanted),
                true, 0, now);
    }
}
