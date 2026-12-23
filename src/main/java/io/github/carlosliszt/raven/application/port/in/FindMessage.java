package io.github.carlosliszt.raven.application.port.in;

import io.github.carlosliszt.raven.domain.delivery.Delivery;
import io.github.carlosliszt.raven.domain.message.Message;

import java.util.List;

public interface FindMessage {

    record Details(Message message, List<Delivery> deliveries) {
    }

    Details find(String id);
}
