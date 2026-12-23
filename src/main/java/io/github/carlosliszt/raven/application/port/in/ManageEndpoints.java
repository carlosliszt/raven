/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.application.port.in;

import io.github.carlosliszt.raven.domain.delivery.Delivery;
import io.github.carlosliszt.raven.domain.endpoint.EndpointStatus;

import java.util.List;

/**
 * Registers endpoints and controls their deliveries.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
public interface ManageEndpoints {

    /**
     * @param secret signs the requests; it is not shown again
     */
    record Registered(EndpointStatus endpoint, String secret) {
    }

    /**
     * @param description may be {@code null}
     * @param events      message types to receive; {@code null} or empty for all
     */
    Registered register(String url, String description, List<String> events);

    List<EndpointStatus> list();

    EndpointStatus get(String id);

    EndpointStatus enable(String id);

    EndpointStatus disable(String id);

    void delete(String id);

    List<Delivery> failedDeliveries(String id);

    /** Gives every failed delivery a new set of attempts and returns how many there were. */
    int retryFailed(String id);
}
