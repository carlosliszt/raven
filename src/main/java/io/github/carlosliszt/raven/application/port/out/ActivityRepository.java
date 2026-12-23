/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.application.port.out;

import io.github.carlosliszt.raven.domain.activity.ActivitySecond;
import io.github.carlosliszt.raven.domain.activity.Attempt;

import java.util.List;

/**
 * Reads the attempts made recently.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
public interface ActivityRepository {

    List<ActivitySecond> lastSeconds(int seconds);

    List<Attempt> latestAttempts(int limit);
}
