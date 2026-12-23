/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.application.service;

import io.github.carlosliszt.raven.application.port.in.RunMaintenance;
import io.github.carlosliszt.raven.application.port.in.ViewActivity;
import io.github.carlosliszt.raven.application.port.out.ActivityRepository;
import io.github.carlosliszt.raven.application.port.out.DeliveryMetrics;
import io.github.carlosliszt.raven.application.port.out.DeliveryRepository;
import io.github.carlosliszt.raven.application.port.out.MessageRepository;
import io.github.carlosliszt.raven.domain.activity.ActivitySecond;
import io.github.carlosliszt.raven.domain.activity.Attempt;
import io.github.carlosliszt.raven.domain.delivery.DeliveryStatus;

import java.time.Duration;
import java.util.List;

/**
 * Reads recent activity and does the periodic cleaning.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
public final class ActivityService implements ViewActivity, RunMaintenance {

    private final ActivityRepository activity;
    private final MessageRepository messages;
    private final DeliveryRepository deliveries;
    private final DeliveryMetrics metrics;
    private final Duration retention;

    public ActivityService(ActivityRepository activity, MessageRepository messages, DeliveryRepository deliveries,
                           DeliveryMetrics metrics, Duration retention) {
        this.activity = activity;
        this.messages = messages;
        this.deliveries = deliveries;
        this.metrics = metrics;
        this.retention = retention;
    }

    @Override
    public List<ActivitySecond> lastSeconds(int seconds) {
        return activity.lastSeconds(seconds);
    }

    @Override
    public List<Attempt> latestAttempts(int limit) {
        return activity.latestAttempts(limit);
    }

    @Override
    public void measureBacklog() {
        metrics.backlog(deliveries.count(DeliveryStatus.PENDING), deliveries.count(DeliveryStatus.FAILED));
    }

    @Override
    public int deleteOldMessages() {
        return messages.deleteOlderThan(retention);
    }
}
