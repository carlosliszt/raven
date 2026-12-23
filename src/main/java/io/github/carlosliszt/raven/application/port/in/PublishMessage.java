package io.github.carlosliszt.raven.application.port.in;

public interface PublishMessage {

    /**
     * @param data           JSON
     * @param idempotencyKey may be {@code null}
     */
    record Command(String type, String data, String idempotencyKey) {
    }

    /**
     * @param created whether the message is new, instead of one already published with the same key
     */
    record Receipt(String messageId, int deliveries, boolean created) {
    }

    Receipt publish(Command command);
}
