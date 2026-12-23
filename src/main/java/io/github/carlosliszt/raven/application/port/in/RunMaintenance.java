/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.application.port.in;

/**
 * Tasks that run from time to time.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
public interface RunMaintenance {

    void measureBacklog();

    /** Returns how many messages were deleted. */
    int deleteOldMessages();
}
