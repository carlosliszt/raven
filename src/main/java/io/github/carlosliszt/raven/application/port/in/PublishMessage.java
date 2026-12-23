/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.application.port.in;

/**
 * Accepts a message to be delivered to every endpoint that wants it.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
public interface PublishMessage {

    /**
     * @param data           JSON
     * @param idempotencyKey may be {@code null}
     */
    record Command(String type, String data, String idempotencyKey) {
    }

    /**
     * @param created whether the message is new, instead of one already published with the same key
     */
    record Receipt(String messageId, int deliveries, boolean created) {
    }

    Receipt publish(Command command);
}
