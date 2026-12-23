package io.github.carlosliszt.raven.store;

import com.fasterxml.jackson.annotation.JsonRawValue;

import java.time.Instant;
import java.util.List;

public record Message(String id, String type, @JsonRawValue String body, Instant createdAt, List<Delivery> deliveries) {

    public record Delivery(long id, String messageId, String type, String endpointId, String status, int attempts,
                           String lastError, Instant nextAttemptAt, Instant finishedAt) {
    }
}
