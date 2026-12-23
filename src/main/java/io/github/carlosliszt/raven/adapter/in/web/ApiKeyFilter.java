/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.adapter.in.web;

import io.github.carlosliszt.raven.config.RavenProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Requires the API key on everything except the dashboard's files and the health check.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
@Component
class ApiKeyFilter extends OncePerRequestFilter {

    private final byte[] expected;
    private final boolean open;

    ApiKeyFilter(RavenProperties properties, @Value("${server.address:}") String address) throws UnknownHostException {
        expected = ("Bearer " + properties.apiKey()).getBytes(StandardCharsets.UTF_8);
        open = properties.apiKey().isEmpty();
        boolean local = !address.isEmpty() && InetAddress.getByName(address).isLoopbackAddress();
        if (open && !local) {
            throw new IllegalStateException("Set raven.api-key to listen on an address other than localhost");
        }
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        return open || path.equals("/actuator/health") || !path.startsWith("/api/") && !path.startsWith("/actuator");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String given = request.getHeader("Authorization");
        if (given != null && MessageDigest.isEqual(expected, given.getBytes(StandardCharsets.UTF_8))) {
            chain.doFilter(request, response);
        } else {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
        }
    }
}
