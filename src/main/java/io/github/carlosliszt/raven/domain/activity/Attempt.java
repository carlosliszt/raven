/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.domain.activity;

import java.time.Instant;

/**
 * One try to deliver a message.
 *
 * @author Carlos Miguel
 * @param error {@code null} if it was delivered
 * @since 1.0.0
 */
public record Attempt(Instant at, String type, String endpointId, int number, long durationMs, String error) {
}
