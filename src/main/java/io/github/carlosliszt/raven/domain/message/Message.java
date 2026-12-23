/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.domain.message;

import io.github.carlosliszt.raven.domain.Ids;
import io.github.carlosliszt.raven.domain.InvalidRequestException;

import java.time.Instant;

/**
 * Something that happened in the application, to be sent to the endpoints.
 *
 * @author Carlos Miguel
 * @param body           JSON sent to the endpoints
 * @param idempotencyKey may be {@code null}
 * @param fingerprint    tells whether two requests with the same key are the same
 * @since 1.0.0
 */
public record Message(String id, String type, String body, String idempotencyKey, String fingerprint,
                      Instant createdAt) {

    private static final int MAX_KEY_LENGTH = 255;

    /**
     * @param data JSON published by the application
     */
    public static Message create(String type, String data, String body, String idempotencyKey, Instant now) {
        return new Message(Ids.create("msg"), type, body, idempotencyKey, Fingerprint.of(type, data), now);
    }

    public static void check(String type, String idempotencyKey) {
        if (type == null || type.isBlank()) throw new InvalidRequestException("type is required");
        if (idempotencyKey != null && (idempotencyKey.isBlank() || idempotencyKey.length() > MAX_KEY_LENGTH)) {
            throw new InvalidRequestException("Idempotency-Key must have 1 to " + MAX_KEY_LENGTH + " characters");
        }
    }
}
