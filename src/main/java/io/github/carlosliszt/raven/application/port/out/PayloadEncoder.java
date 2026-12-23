/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.application.port.out;

import java.time.Instant;

/**
 * Writes the body of the requests.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
public interface PayloadEncoder {

    /** Builds the JSON that endpoints receive. */
    String encode(String type, Instant timestamp, String data);
}
