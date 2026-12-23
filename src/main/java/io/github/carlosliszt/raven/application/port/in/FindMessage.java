/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.application.port.in;

import io.github.carlosliszt.raven.domain.delivery.Delivery;
import io.github.carlosliszt.raven.domain.message.Message;

import java.util.List;

/**
 * Shows a message and how its deliveries are going.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
public interface FindMessage {

    record Details(Message message, List<Delivery> deliveries) {
    }

    Details find(String id);
}
