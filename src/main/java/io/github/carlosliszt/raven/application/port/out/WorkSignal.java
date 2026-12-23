/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.application.port.out;

/**
 * Tells the workers that there may be something to deliver.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
public interface WorkSignal {

    /** Makes the workers look for deliveries now instead of at the next poll. */
    void wake();
}
