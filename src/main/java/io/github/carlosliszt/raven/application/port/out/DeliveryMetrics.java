package io.github.carlosliszt.raven.application.port.out;

import io.github.carlosliszt.raven.domain.delivery.DeliveryResult;

import java.time.Duration;

public interface DeliveryMetrics {

    void attempted(DeliveryResult result);

    /**
     * @param latency time since the message was accepted
     */
    void delivered(Duration latency);

    void backlog(long pending, long failed);
}
