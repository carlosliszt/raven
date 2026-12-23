/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.adapter.in.web;

import io.github.carlosliszt.raven.application.port.in.ManageEndpoints;
import io.github.carlosliszt.raven.application.port.in.ViewActivity;
import io.github.carlosliszt.raven.domain.activity.ActivitySecond;
import io.github.carlosliszt.raven.domain.activity.Attempt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Everything the dashboard shows, in one request.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
@RestController
class StatusController {

    private static final int SECONDS = 60;
    private static final int ATTEMPTS = 14;

    private final ManageEndpoints endpoints;
    private final ViewActivity activity;

    record Status(List<EndpointResponse> endpoints, List<ActivitySecond> seconds, List<Attempt> attempts) {
    }

    StatusController(ManageEndpoints endpoints, ViewActivity activity) {
        this.endpoints = endpoints;
        this.activity = activity;
    }

    @GetMapping("/api/status")
    Status status() {
        return new Status(endpoints.list().stream().map(EndpointResponse::of).toList(), activity.lastSeconds(SECONDS),
                activity.latestAttempts(ATTEMPTS));
    }
}
