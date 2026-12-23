/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.domain.message;

/**
 * The same key came with a different message.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
public final class IdempotencyConflictException extends RuntimeException {

    public IdempotencyConflictException() {
        super("Idempotency-Key was already used for a different message");
    }
}
