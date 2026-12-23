package io.github.carlosliszt.raven.application.port.out;

import io.github.carlosliszt.raven.domain.delivery.DeliveryJob;
import io.github.carlosliszt.raven.domain.delivery.DeliveryResult;

public interface WebhookSender {

    /** Never throws: a request that could not be made is a failed result. */
    DeliveryResult send(DeliveryJob job);
}
