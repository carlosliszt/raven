/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.adapter.in.web;

import com.fasterxml.jackson.annotation.JsonRawValue;
import io.github.carlosliszt.raven.application.port.in.FindMessage;
import io.github.carlosliszt.raven.application.port.in.FindMessage.Details;
import io.github.carlosliszt.raven.application.port.in.PublishMessage;
import io.github.carlosliszt.raven.application.port.in.PublishMessage.Command;
import io.github.carlosliszt.raven.application.port.in.PublishMessage.Receipt;
import io.github.carlosliszt.raven.domain.delivery.Delivery;
import io.github.carlosliszt.raven.domain.message.Message;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;

/**
 * REST API for messages.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
@RestController
@RequestMapping("/api/messages")
class MessageController {

    private final PublishMessage publisher;
    private final FindMessage messages;
    private final JsonMapper json;

    record NewMessage(String type, JsonNode data) {
    }

    record Accepted(String id, int deliveries) {
    }

    record MessageResponse(String id, String type, @JsonRawValue String body, Instant createdAt,
                           List<Delivery> deliveries) {
    }

    MessageController(PublishMessage publisher, FindMessage messages, JsonMapper json) {
        this.publisher = publisher;
        this.messages = messages;
        this.json = json;
    }

    /** Answers 202 for a new message and 200 when the key was already used for the same one. */
    @PostMapping
    ResponseEntity<Accepted> publish(@RequestBody NewMessage request,
                                     @RequestHeader(name = "Idempotency-Key", required = false) String key) {
        Receipt receipt = publisher.publish(new Command(request.type(), json.writeValueAsString(request.data()), key));
        return ResponseEntity.status(receipt.created() ? HttpStatus.ACCEPTED : HttpStatus.OK)
                .body(new Accepted(receipt.messageId(), receipt.deliveries()));
    }

    @GetMapping("/{id}")
    MessageResponse get(@PathVariable String id) {
        Details details = messages.find(id);
        Message message = details.message();
        return new MessageResponse(message.id(), message.type(), message.body(), message.createdAt(),
                details.deliveries());
    }
}
