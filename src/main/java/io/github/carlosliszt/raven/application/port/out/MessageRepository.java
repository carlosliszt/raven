/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.application.port.out;

import io.github.carlosliszt.raven.domain.message.Message;

import java.time.Duration;
import java.util.Optional;

/**
 * Stores messages, unique by idempotency key.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
public interface MessageRepository {

    /** Returns {@code false} if there is already a message with the same key. */
    boolean save(Message message);

    Optional<Message> find(String id);

    Optional<Message> findByKey(String idempotencyKey);

    /** Keeps the ones still being delivered. */
    int deleteOlderThan(Duration age);
}
