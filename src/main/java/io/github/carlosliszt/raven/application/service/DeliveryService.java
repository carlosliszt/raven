/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.application.service;

import io.github.carlosliszt.raven.application.port.in.DeliverMessages;
import io.github.carlosliszt.raven.application.port.out.DeliveryMetrics;
import io.github.carlosliszt.raven.application.port.out.DeliveryQueue;
import io.github.carlosliszt.raven.application.port.out.DeliveryQueue.Turn;
import io.github.carlosliszt.raven.application.port.out.Transactions;
import io.github.carlosliszt.raven.application.port.out.WebhookSender;
import io.github.carlosliszt.raven.domain.delivery.DeliveryJob;
import io.github.carlosliszt.raven.domain.delivery.DeliveryResult;
import io.github.carlosliszt.raven.domain.delivery.RetryPolicy;
import io.github.carlosliszt.raven.domain.endpoint.PausePolicy;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * Decides what is sent next and what happens after each attempt.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
public final class DeliveryService implements DeliverMessages {

    private final DeliveryQueue queue;
    private final WebhookSender sender;
    private final DeliveryMetrics metrics;
    private final Transactions transactions;
    private final RetryPolicy retries;
    private final PausePolicy pauses;
    private final Duration lease;
    private final Clock clock;

    /**
     * @param lease time a worker has to finish a delivery before another one may claim it
     */
    public DeliveryService(DeliveryQueue queue, WebhookSender sender, DeliveryMetrics metrics,
                           Transactions transactions, RetryPolicy retries, PausePolicy pauses, Duration lease,
                           Clock clock) {
        this.queue = queue;
        this.sender = sender;
        this.metrics = metrics;
        this.transactions = transactions;
        this.retries = retries;
        this.pauses = pauses;
        this.lease = lease;
        this.clock = clock;
    }

    @Override
    public List<DeliveryJob> claim(int limit) {
        return transactions.run(() -> {
            Optional<Turn> turn = queue.lockNextEndpoint();
            if (turn.isEmpty()) return List.of();
            String endpoint = turn.get().endpointId();
            // Counted with the endpoint locked, since another instance may have claimed just before.
            int free = Math.min(limit, pauses.allowedAtOnce(turn.get().failures()) - queue.running(endpoint));
            return free > 0 ? queue.claim(endpoint, free, lease) : List.of();
        });
    }

    @Override
    public void deliver(DeliveryJob job) {
        DeliveryResult result = sender.send(job);
        complete(job, result);
        metrics.attempted(result);
        if (result.success()) metrics.delivered(Duration.between(job.createdAt(), clock.instant()));
    }

    void complete(DeliveryJob job, DeliveryResult result) {
        transactions.execute(() -> {
            int failures = queue.lockFailures(job.endpointId());
            if (result.success()) succeed(job, failures);
            else fail(job, result, failures + 1);
            queue.recordAttempt(job, result);
        });
    }

    /** Accepted even from an expired lease: the endpoint has the message, so it must not be sent again. */
    private void succeed(DeliveryJob job, int failures) {
        if (failures > 0) queue.clearFailures(job.endpointId());
        queue.markDelivered(job);
        if (pauses.isPaused(failures)) queue.releaseWaiting(job.endpointId());
    }

    private void fail(DeliveryJob job, DeliveryResult result, int failures) {
        queue.saveFailures(job.endpointId(), failures, pauses.pause(failures));
        if (result.gone()) queue.disable(job.endpointId());
        if (job.isLastAttempt()) queue.giveUp(job, result.error());
        else queue.reschedule(job, result.error(), retries.delay(job, result));
    }
}
