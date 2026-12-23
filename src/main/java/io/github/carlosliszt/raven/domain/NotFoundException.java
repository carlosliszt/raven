/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.domain;

/**
 * The endpoint or message does not exist.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
public final class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
