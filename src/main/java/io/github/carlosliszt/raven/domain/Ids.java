/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.domain;

import java.util.UUID;

/**
 * Creates identifiers with a prefix that tells what they are.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
public final class Ids {

    private Ids() {
    }

    public static String create(String prefix) {
        return prefix + "_" + UUID.randomUUID().toString().replace("-", "");
    }
}
