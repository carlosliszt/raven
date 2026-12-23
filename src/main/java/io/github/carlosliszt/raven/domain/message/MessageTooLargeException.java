/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.domain.message;

/**
 * The message is over the size limit.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
public final class MessageTooLargeException extends RuntimeException {

    public MessageTooLargeException(long limit) {
        super("Message is larger than " + limit + " bytes");
    }
}
