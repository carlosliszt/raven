/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.domain.delivery;

/**
 * Where a delivery is. A failed one ran out of attempts.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
public enum DeliveryStatus {
    PENDING, DELIVERED, FAILED
}
