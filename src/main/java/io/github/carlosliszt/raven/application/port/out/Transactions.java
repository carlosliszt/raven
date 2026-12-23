/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.application.port.out;

import java.util.function.Supplier;

/**
 * Runs work that must be saved completely or not at all.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
public interface Transactions {

    <T> T run(Supplier<T> work);

    default void execute(Runnable work) {
        run(() -> {
            work.run();
            return null;
        });
    }
}
