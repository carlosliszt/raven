package io.github.carlosliszt.raven.application.port.in;

import io.github.carlosliszt.raven.domain.delivery.DeliveryJob;

import java.util.List;

public interface DeliverMessages {

    /** Claims deliveries of the endpoint that has waited the longest for its turn. */
    List<DeliveryJob> claim(int limit);

    void deliver(DeliveryJob job);
}
