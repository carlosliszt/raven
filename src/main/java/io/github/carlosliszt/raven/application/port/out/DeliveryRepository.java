/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.application.port.out;

import io.github.carlosliszt.raven.domain.delivery.Delivery;
import io.github.carlosliszt.raven.domain.delivery.DeliveryStatus;
import io.github.carlosliszt.raven.domain.message.Message;

import java.util.List;

/**
 * Stores deliveries. Claiming them is up to the {@link DeliveryQueue}.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
public interface DeliveryRepository {

    /** Creates a delivery for each endpoint that wants the message and returns how many there are. */
    int createFor(Message message, int attemptLimit);

    List<Delivery> ofMessage(String messageId);

    List<Delivery> failedOf(String endpointId, int limit);

    int retryFailed(String endpointId, int extraAttempts);

    long count(DeliveryStatus status);
}
