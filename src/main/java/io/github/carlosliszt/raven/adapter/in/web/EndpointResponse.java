package io.github.carlosliszt.raven.adapter.in.web;

import io.github.carlosliszt.raven.domain.endpoint.Endpoint;
import io.github.carlosliszt.raven.domain.endpoint.EndpointStatus;

import java.time.Instant;
import java.util.List;

record EndpointResponse(String id, String url, String description, List<String> events, boolean enabled, boolean paused,
                        int failures, int pending, int failed, Instant createdAt) {

    static EndpointResponse of(EndpointStatus status) {
        Endpoint endpoint = status.endpoint();
        return new EndpointResponse(endpoint.id(), endpoint.url(), endpoint.description(), endpoint.events(),
                endpoint.enabled(), status.paused(), endpoint.failures(), status.pending(), status.failed(),
                endpoint.createdAt());
    }
}
