/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.config;

import io.github.carlosliszt.raven.application.port.out.ActivityRepository;
import io.github.carlosliszt.raven.application.port.out.DeliveryMetrics;
import io.github.carlosliszt.raven.application.port.out.DeliveryQueue;
import io.github.carlosliszt.raven.application.port.out.DeliveryRepository;
import io.github.carlosliszt.raven.application.port.out.EndpointRepository;
import io.github.carlosliszt.raven.application.port.out.HostChecker;
import io.github.carlosliszt.raven.application.port.out.MessageRepository;
import io.github.carlosliszt.raven.application.port.out.PayloadEncoder;
import io.github.carlosliszt.raven.application.port.out.Transactions;
import io.github.carlosliszt.raven.application.port.out.WebhookSender;
import io.github.carlosliszt.raven.application.port.out.WorkSignal;
import io.github.carlosliszt.raven.application.service.ActivityService;
import io.github.carlosliszt.raven.application.service.DeliveryService;
import io.github.carlosliszt.raven.application.service.EndpointService;
import io.github.carlosliszt.raven.application.service.MessageService;
import io.github.carlosliszt.raven.domain.delivery.RetryPolicy;
import io.github.carlosliszt.raven.domain.endpoint.PausePolicy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Builds the application, which knows nothing about Spring.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
@Configuration(proxyBeanMethods = false)
class UseCaseConfiguration {

    private static final int LEASE_TIMEOUTS = 3;

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    PausePolicy pausePolicy(RavenProperties properties) {
        return new PausePolicy(properties.pauseAfter(), properties.baseDelay(), properties.maxPause(),
                properties.maxPerEndpoint());
    }

    @Bean
    RetryPolicy retryPolicy(RavenProperties properties) {
        return new RetryPolicy(properties.maxAttempts(), properties.baseDelay(), properties.maxDelay());
    }

    @Bean
    MessageService messageService(MessageRepository messages, DeliveryRepository deliveries, PayloadEncoder encoder,
                                  Transactions transactions, WorkSignal signal, Clock clock, RetryPolicy retries,
                                  RavenProperties properties) {
        return new MessageService(messages, deliveries, encoder, transactions, signal, clock, retries.maxAttempts(),
                properties.maxPayload().toBytes());
    }

    @Bean
    EndpointService endpointService(EndpointRepository endpoints, DeliveryRepository deliveries, DeliveryQueue queue,
                                    HostChecker hosts, Transactions transactions, WorkSignal signal, Clock clock,
                                    RetryPolicy retries) {
        return new EndpointService(endpoints, deliveries, queue, hosts, transactions, signal, clock,
                retries.maxAttempts());
    }

    @Bean
    DeliveryService deliveryService(DeliveryQueue queue, WebhookSender sender, DeliveryMetrics metrics,
                                    Transactions transactions, RetryPolicy retries, PausePolicy pauses, Clock clock,
                                    RavenProperties properties) {
        return new DeliveryService(queue, sender, metrics, transactions, retries, pauses,
                properties.timeout().multipliedBy(LEASE_TIMEOUTS), clock);
    }

    @Bean
    ActivityService activityService(ActivityRepository activity, MessageRepository messages,
                                    DeliveryRepository deliveries, DeliveryMetrics metrics,
                                    RavenProperties properties) {
        return new ActivityService(activity, messages, deliveries, metrics, properties.retention());
    }
}
