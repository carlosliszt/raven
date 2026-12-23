/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.application.service;

import io.github.carlosliszt.raven.application.port.in.ManageEndpoints;
import io.github.carlosliszt.raven.application.port.out.DeliveryQueue;
import io.github.carlosliszt.raven.application.port.out.DeliveryRepository;
import io.github.carlosliszt.raven.application.port.out.EndpointRepository;
import io.github.carlosliszt.raven.application.port.out.HostChecker;
import io.github.carlosliszt.raven.application.port.out.Transactions;
import io.github.carlosliszt.raven.application.port.out.WorkSignal;
import io.github.carlosliszt.raven.domain.InvalidRequestException;
import io.github.carlosliszt.raven.domain.NotFoundException;
import io.github.carlosliszt.raven.domain.delivery.Delivery;
import io.github.carlosliszt.raven.domain.delivery.Signer;
import io.github.carlosliszt.raven.domain.endpoint.Endpoint;
import io.github.carlosliszt.raven.domain.endpoint.EndpointStatus;
import io.github.carlosliszt.raven.domain.endpoint.EndpointUrl;

import java.net.UnknownHostException;
import java.time.Clock;
import java.util.List;

/**
 * Checks and stores endpoints, and resumes deliveries when asked.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
public final class EndpointService implements ManageEndpoints {

    private static final int MAX_LISTED = 100;

    private final EndpointRepository endpoints;
    private final DeliveryRepository deliveries;
    private final DeliveryQueue queue;
    private final HostChecker hosts;
    private final Transactions transactions;
    private final WorkSignal signal;
    private final Clock clock;
    private final int maxAttempts;

    public EndpointService(EndpointRepository endpoints, DeliveryRepository deliveries, DeliveryQueue queue,
                           HostChecker hosts, Transactions transactions, WorkSignal signal, Clock clock,
                           int maxAttempts) {
        this.endpoints = endpoints;
        this.deliveries = deliveries;
        this.queue = queue;
        this.hosts = hosts;
        this.transactions = transactions;
        this.signal = signal;
        this.clock = clock;
        this.maxAttempts = maxAttempts;
    }

    @Override
    public Registered register(String url, String description, List<String> events) {
        EndpointUrl target = EndpointUrl.parse(url);
        checkHost(target.host());
        Endpoint endpoint = Endpoint.create(target, description, events, clock.instant());
        String secret = Signer.newSecret();
        endpoints.save(endpoint, secret);
        return new Registered(new EndpointStatus(endpoint, false, 0, 0), secret);
    }

    private void checkHost(String host) {
        try {
            if (!hosts.allows(host)) throw new InvalidRequestException("url points to an internal address");
        } catch (UnknownHostException exception) {
            throw new InvalidRequestException("url has an unknown host");
        }
    }

    @Override
    public List<EndpointStatus> list() {
        return endpoints.list();
    }

    @Override
    public EndpointStatus get(String id) {
        return endpoints.find(id).orElseThrow(EndpointService::unknown);
    }

    @Override
    public EndpointStatus enable(String id) {
        transactions.execute(() -> {
            if (!endpoints.setEnabled(id, true)) throw unknown();
            queue.releaseWaiting(id);
        });
        signal.wake();
        return get(id);
    }

    @Override
    public EndpointStatus disable(String id) {
        if (!endpoints.setEnabled(id, false)) throw unknown();
        return get(id);
    }

    @Override
    public void delete(String id) {
        if (!endpoints.delete(id)) throw unknown();
    }

    @Override
    public List<Delivery> failedDeliveries(String id) {
        get(id);
        return deliveries.failedOf(id, MAX_LISTED);
    }

    @Override
    public int retryFailed(String id) {
        get(id);
        int retried = deliveries.retryFailed(id, maxAttempts);
        signal.wake();
        return retried;
    }

    private static NotFoundException unknown() {
        return new NotFoundException("Unknown endpoint");
    }
}
