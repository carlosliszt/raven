/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.application.service;

import io.github.carlosliszt.raven.application.port.in.FindMessage;
import io.github.carlosliszt.raven.application.port.in.PublishMessage;
import io.github.carlosliszt.raven.application.port.out.DeliveryRepository;
import io.github.carlosliszt.raven.application.port.out.MessageRepository;
import io.github.carlosliszt.raven.application.port.out.PayloadEncoder;
import io.github.carlosliszt.raven.application.port.out.Transactions;
import io.github.carlosliszt.raven.application.port.out.WorkSignal;
import io.github.carlosliszt.raven.domain.NotFoundException;
import io.github.carlosliszt.raven.domain.message.IdempotencyConflictException;
import io.github.carlosliszt.raven.domain.message.Message;
import io.github.carlosliszt.raven.domain.message.MessageTooLargeException;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;

/**
 * Stores each message once and creates its deliveries.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
public final class MessageService implements PublishMessage, FindMessage {

    private final MessageRepository messages;
    private final DeliveryRepository deliveries;
    private final PayloadEncoder encoder;
    private final Transactions transactions;
    private final WorkSignal signal;
    private final Clock clock;
    private final int maxAttempts;
    private final long maxPayload;

    /**
     * @param maxPayload in bytes
     */
    public MessageService(MessageRepository messages, DeliveryRepository deliveries, PayloadEncoder encoder,
                          Transactions transactions, WorkSignal signal, Clock clock, int maxAttempts, long maxPayload) {
        this.messages = messages;
        this.deliveries = deliveries;
        this.encoder = encoder;
        this.transactions = transactions;
        this.signal = signal;
        this.clock = clock;
        this.maxAttempts = maxAttempts;
        this.maxPayload = maxPayload;
    }

    /** Stores the message and its deliveries together, so an accepted message is never left without them. */
    @Override
    public Receipt publish(Command command) {
        Message.check(command.type(), command.idempotencyKey());
        Instant now = clock.instant();
        String body = encoder.encode(command.type(), now, command.data());
        if (body.getBytes(StandardCharsets.UTF_8).length > maxPayload) throw new MessageTooLargeException(maxPayload);
        Message message = Message.create(command.type(), command.data(), body, command.idempotencyKey(), now);

        Receipt receipt = transactions.run(() -> messages.save(message)
                ? new Receipt(message.id(), deliveries.createFor(message, maxAttempts), true)
                : repeated(message));
        if (receipt.created()) signal.wake();
        return receipt;
    }

    private Receipt repeated(Message message) {
        Message first = messages.findByKey(message.idempotencyKey()).orElseThrow();
        if (!first.fingerprint().equals(message.fingerprint())) throw new IdempotencyConflictException();
        return new Receipt(first.id(), deliveries.ofMessage(first.id()).size(), false);
    }

    @Override
    public Details find(String id) {
        Message message = messages.find(id).orElseThrow(() -> new NotFoundException("Unknown message"));
        return new Details(message, deliveries.ofMessage(id));
    }
}
