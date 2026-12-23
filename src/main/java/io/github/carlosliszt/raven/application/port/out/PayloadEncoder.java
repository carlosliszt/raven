package io.github.carlosliszt.raven.application.port.out;

import java.time.Instant;

public interface PayloadEncoder {

    /** Builds the JSON that endpoints receive. */
    String encode(String type, Instant timestamp, String data);
}
