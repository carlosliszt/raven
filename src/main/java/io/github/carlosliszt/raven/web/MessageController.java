package io.github.carlosliszt.raven.web;

import io.github.carlosliszt.raven.RavenProperties;
import io.github.carlosliszt.raven.delivery.Dispatcher;
import io.github.carlosliszt.raven.store.Message;
import io.github.carlosliszt.raven.store.MessageStore;
import io.github.carlosliszt.raven.store.MessageStore.Published;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;

@RestController
@RequestMapping("/api/messages")
class MessageController {

    private static final int MAX_KEY_LENGTH = 255;

    private final MessageStore messages;
    private final Dispatcher dispatcher;
    private final JsonMapper json;
    private final long maxPayload;

    record NewMessage(String type, JsonNode data) {
    }

    record Accepted(String id, int deliveries) {
    }

    /** What endpoints receive. */
    private record Body(String type, Instant timestamp, JsonNode data) {
    }

    MessageController(MessageStore messages, Dispatcher dispatcher, JsonMapper json, RavenProperties properties) {
        this.messages = messages;
        this.dispatcher = dispatcher;
        this.json = json;
        this.maxPayload = properties.maxPayload().toBytes();
    }

    /** Answers 202 for a new message and 200 when the key was already used for the same one. */
    @PostMapping
    ResponseEntity<Accepted> publish(@RequestBody NewMessage request,
                                     @RequestHeader(name = "Idempotency-Key", required = false) String key) {
        if (request.type() == null || request.type().isBlank()) throw error(HttpStatus.BAD_REQUEST, "type is required");
        if (key != null && (key.isBlank() || key.length() > MAX_KEY_LENGTH)) {
            throw error(HttpStatus.BAD_REQUEST, "Idempotency-Key must have 1 to " + MAX_KEY_LENGTH + " characters");
        }
        String body = json.writeValueAsString(new Body(request.type(), Instant.now(), request.data()));
        if (body.getBytes(StandardCharsets.UTF_8).length > maxPayload) {
            throw error(HttpStatus.CONTENT_TOO_LARGE, "Message is larger than " + maxPayload + " bytes");
        }
        String fingerprint = sha256(json.writeValueAsString(request));
        Published published = messages.publish(request.type(), body, key, fingerprint);
        if (!published.fingerprint().equals(fingerprint)) {
            throw error(HttpStatus.CONFLICT, "Idempotency-Key was already used for a different message");
        }
        if (published.created()) dispatcher.wake();
        return ResponseEntity.status(published.created() ? HttpStatus.ACCEPTED : HttpStatus.OK)
                .body(new Accepted(published.id(), published.deliveries()));
    }

    @GetMapping("/{id}")
    Message get(@PathVariable String id) {
        return messages.find(id).orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Unknown message"));
    }

    private static String sha256(String text) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static ResponseStatusException error(HttpStatus status, String reason) {
        return new ResponseStatusException(status, reason);
    }
}
