/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.adapter.in.web;

import io.github.carlosliszt.raven.application.port.in.ManageEndpoints;
import io.github.carlosliszt.raven.application.port.in.ManageEndpoints.Registered;
import io.github.carlosliszt.raven.domain.delivery.Delivery;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * REST API for endpoints.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
@RestController
@RequestMapping("/api/endpoints")
class EndpointController {

    private final ManageEndpoints endpoints;

    record NewEndpoint(String url, String description, List<String> events) {
    }

    record CreatedEndpoint(EndpointResponse endpoint, String secret) {
    }

    EndpointController(ManageEndpoints endpoints) {
        this.endpoints = endpoints;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    CreatedEndpoint create(@RequestBody NewEndpoint request) {
        Registered registered = endpoints.register(request.url(), request.description(), request.events());
        return new CreatedEndpoint(EndpointResponse.of(registered.endpoint()), registered.secret());
    }

    @GetMapping
    List<EndpointResponse> list() {
        return endpoints.list().stream().map(EndpointResponse::of).toList();
    }

    @GetMapping("/{id}")
    EndpointResponse get(@PathVariable String id) {
        return EndpointResponse.of(endpoints.get(id));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable String id) {
        endpoints.delete(id);
    }

    @PostMapping("/{id}/disable")
    EndpointResponse disable(@PathVariable String id) {
        return EndpointResponse.of(endpoints.disable(id));
    }

    @PostMapping("/{id}/enable")
    EndpointResponse enable(@PathVariable String id) {
        return EndpointResponse.of(endpoints.enable(id));
    }

    @GetMapping("/{id}/failed")
    List<Delivery> failed(@PathVariable String id) {
        return endpoints.failedDeliveries(id);
    }

    @PostMapping("/{id}/retry")
    Map<String, Integer> retry(@PathVariable String id) {
        return Map.of("retried", endpoints.retryFailed(id));
    }
}
