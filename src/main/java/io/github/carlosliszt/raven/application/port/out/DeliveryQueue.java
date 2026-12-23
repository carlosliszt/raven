/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.application.port.out;

import io.github.carlosliszt.raven.domain.delivery.DeliveryJob;
import io.github.carlosliszt.raven.domain.delivery.DeliveryResult;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * Claims are leases: if the worker dies, the delivery becomes available again when the lease ends. Every method must
 * run in a transaction, which locks the endpoint before its deliveries.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
public interface DeliveryQueue {

    /**
     * @param failures failures in a row
     */
    record Turn(String endpointId, int failures) {
    }

    /** Locks the endpoint with work to do that was served the longest ago. */
    Optional<Turn> lockNextEndpoint();

    /** Deliveries of a locked endpoint being sent now, by any instance. */
    int running(String endpointId);

    List<DeliveryJob> claim(String endpointId, int limit, Duration lease);

    /** Locks the endpoint and returns its failures in a row, or 0 if it was deleted. */
    int lockFailures(String endpointId);

    void clearFailures(String endpointId);

    /**
     * @param pause zero to keep it active
     */
    void saveFailures(String endpointId, int failures, Duration pause);

    void disable(String endpointId);

    void markDelivered(DeliveryJob job);

    /** Does nothing if the delivery was claimed again. */
    void reschedule(DeliveryJob job, String error, Duration delay);

    /** Does nothing if the delivery was claimed again. */
    void giveUp(DeliveryJob job, String error);

    void recordAttempt(DeliveryJob job, DeliveryResult result);

    /** Makes everything that waits for this endpoint due now. */
    void releaseWaiting(String endpointId);
}
