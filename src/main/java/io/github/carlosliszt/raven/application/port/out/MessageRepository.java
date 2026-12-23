package io.github.carlosliszt.raven.application.port.out;

import io.github.carlosliszt.raven.domain.message.Message;

import java.time.Duration;
import java.util.Optional;

public interface MessageRepository {

    /** Returns {@code false} if there is already a message with the same key. */
    boolean save(Message message);

    Optional<Message> find(String id);

    Optional<Message> findByKey(String idempotencyKey);

    /** Keeps the ones still being delivered. */
    int deleteOlderThan(Duration age);
}
