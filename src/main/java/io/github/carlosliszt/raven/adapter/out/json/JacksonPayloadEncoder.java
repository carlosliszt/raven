/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.adapter.out.json;

import com.fasterxml.jackson.annotation.JsonRawValue;
import io.github.carlosliszt.raven.application.port.out.PayloadEncoder;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;

/**
 * Encodes payloads with Jackson, without parsing the data again.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
@Component
class JacksonPayloadEncoder implements PayloadEncoder {

    private final JsonMapper json;

    private record Payload(String type, Instant timestamp, @JsonRawValue String data) {
    }

    JacksonPayloadEncoder(JsonMapper json) {
        this.json = json;
    }

    @Override
    public String encode(String type, Instant timestamp, String data) {
        return json.writeValueAsString(new Payload(type, timestamp, data));
    }
}
