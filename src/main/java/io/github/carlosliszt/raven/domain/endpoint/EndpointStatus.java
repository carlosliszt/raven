/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.domain.endpoint;

/**
 * An endpoint and the deliveries it has not received.
 *
 * @author Carlos Miguel
 * @param paused  whether it is being probed after failing repeatedly
 * @param pending deliveries waiting
 * @param failed  deliveries that ran out of attempts
 * @since 1.0.0
 */
public record EndpointStatus(Endpoint endpoint, boolean paused, int pending, int failed) {
}
