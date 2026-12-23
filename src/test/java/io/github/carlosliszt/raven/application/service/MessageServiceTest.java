/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.application.service;

import io.github.carlosliszt.raven.application.port.in.PublishMessage.Command;
import io.github.carlosliszt.raven.application.port.in.PublishMessage.Receipt;
import io.github.carlosliszt.raven.application.port.out.DeliveryRepository;
import io.github.carlosliszt.raven.application.port.out.MessageRepository;
import io.github.carlosliszt.raven.application.port.out.Transactions;
import io.github.carlosliszt.raven.domain.InvalidRequestException;
import io.github.carlosliszt.raven.domain.message.IdempotencyConflictException;
import io.github.carlosliszt.raven.domain.message.Message;
import io.github.carlosliszt.raven.domain.message.MessageTooLargeException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Runs without Spring or a database.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
class MessageServiceTest {

    private final Map<String, Message> byKey = new HashMap<>();
    private final AtomicInteger signals = new AtomicInteger();
    private MessageService service;

    @BeforeEach
    void setUp() {
        MessageRepository messages = mock(MessageRepository.class);
        when(messages.save(any())).thenAnswer(call -> {
            Message message = call.getArgument(0);
            return message.idempotencyKey() == null || byKey.putIfAbsent(message.idempotencyKey(), message) == null;
        });
        when(messages.findByKey(anyString()))
                .thenAnswer(call -> Optional.ofNullable(byKey.get(call.<String>getArgument(0))));
        DeliveryRepository deliveries = mock(DeliveryRepository.class);
        when(deliveries.createFor(any(), anyInt())).thenReturn(2);
        when(deliveries.ofMessage(anyString())).thenReturn(List.of());
        Transactions transactions = new Transactions() {
            @Override
            public <T> T run(Supplier<T> work) {
                return work.get();
            }
        };
        service = new MessageService(messages, deliveries, (type, timestamp, data) -> data, transactions,
                signals::incrementAndGet, Clock.fixed(Instant.EPOCH, ZoneOffset.UTC), 3, 20);
    }

    @Test
    void aNewMessageWakesTheWorkers() {
        Receipt receipt = service.publish(new Command("a", "{}", null));
        assertTrue(receipt.created());
        assertEquals(2, receipt.deliveries());
        assertEquals(1, signals.get());
    }

    @Test
    void theSameKeyReturnsTheFirstMessage() {
        Receipt first = service.publish(new Command("a", "1", "key"));
        Receipt again = service.publish(new Command("a", "1", "key"));
        assertEquals(first.messageId(), again.messageId());
        assertFalse(again.created());
        assertEquals(1, signals.get());
        assertThrows(IdempotencyConflictException.class, () -> service.publish(new Command("a", "2", "key")));
        assertThrows(IdempotencyConflictException.class, () -> service.publish(new Command("b", "1", "key")));
    }

    @Test
    void refusesInvalidMessages() {
        assertThrows(InvalidRequestException.class, () -> service.publish(new Command(" ", "1", null)));
        assertThrows(InvalidRequestException.class, () -> service.publish(new Command("a", "1", " ")));
        assertThrows(InvalidRequestException.class, () -> service.publish(new Command("a", "1", "k".repeat(256))));
        assertThrows(MessageTooLargeException.class, () -> service.publish(new Command("a", "x".repeat(21), null)));
        assertTrue(byKey.isEmpty());
    }
}
