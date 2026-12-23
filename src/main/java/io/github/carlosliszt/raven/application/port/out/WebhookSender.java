/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.application.port.out;

import io.github.carlosliszt.raven.domain.delivery.DeliveryJob;
import io.github.carlosliszt.raven.domain.delivery.DeliveryResult;

/**
 * Delivers a message to its endpoint.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
public interface WebhookSender {

    /** Never throws: a request that could not be made is a failed result. */
    DeliveryResult send(DeliveryJob job);
}
