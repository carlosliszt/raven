/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.application.port.out;

import java.net.UnknownHostException;

/**
 * Keeps endpoints from reaching the internal network through this service.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
public interface HostChecker {

    boolean allows(String host) throws UnknownHostException;
}
