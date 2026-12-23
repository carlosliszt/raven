/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.domain.activity;

import java.time.Instant;

/**
 * Attempts that ended within one second.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
public record ActivitySecond(Instant at, int delivered, int failed) {
}
