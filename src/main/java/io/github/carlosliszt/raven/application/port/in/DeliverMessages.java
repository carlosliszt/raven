/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.application.port.in;

import io.github.carlosliszt.raven.domain.delivery.DeliveryJob;

import java.util.List;

/**
 * Used by the workers to take deliveries and send them.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
public interface DeliverMessages {

    /** Claims deliveries of the endpoint that has waited the longest for its turn. */
    List<DeliveryJob> claim(int limit);

    void deliver(DeliveryJob job);
}
