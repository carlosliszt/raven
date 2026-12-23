/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.adapter.out.http;

import io.github.carlosliszt.raven.application.port.out.HostChecker;
import io.github.carlosliszt.raven.application.port.out.WebhookSender;
import io.github.carlosliszt.raven.config.RavenProperties;
import io.github.carlosliszt.raven.domain.delivery.DeliveryJob;
import io.github.carlosliszt.raven.domain.delivery.DeliveryResult;
import io.github.carlosliszt.raven.domain.delivery.Signer;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpClient.Redirect;
import java.net.http.HttpClient.Version;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Sends signed requests. Does not follow redirects, which could lead to an internal address.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
@Component
class HttpWebhookSender implements WebhookSender {

    private final HostChecker hosts;
    private final Duration timeout;
    private final HttpClient client;

    HttpWebhookSender(HostChecker hosts, RavenProperties properties) {
        this.hosts = hosts;
        this.timeout = properties.timeout();
        this.client = HttpClient.newBuilder()
                .version(Version.HTTP_1_1)
                .followRedirects(Redirect.NEVER)
                .connectTimeout(timeout)
                .build();
    }

    @Override
    public DeliveryResult send(DeliveryJob job) {
        long start = System.nanoTime();
        try {
            URI url = URI.create(job.url());
            if (!hosts.allows(url.getHost())) return failure("Address not allowed", start);
            HttpResponse<Void> response = exchange(request(url, job));
            int status = response.statusCode();
            String error = status / 100 == 2 ? null : "HTTP " + status;
            return new DeliveryResult(status, error, retryAfter(response), since(start));
        } catch (UnknownHostException exception) {
            return failure("Unknown host", start);
        } catch (TimeoutException exception) {
            return failure("Timed out", start);
        } catch (ExecutionException exception) {
            return failure("Could not connect: " + exception.getCause().getClass().getSimpleName(), start);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return failure("Interrupted", start);
        }
    }

    private static HttpRequest request(URI url, DeliveryJob job) {
        long timestamp = Instant.now().getEpochSecond();
        return HttpRequest.newBuilder(url)
                .header("Content-Type", "application/json")
                .header("User-Agent", "raven")
                .header("webhook-id", job.messageId())
                .header("webhook-timestamp", String.valueOf(timestamp))
                .header("webhook-signature", Signer.sign(job.secret(), job.messageId(), timestamp, job.body()))
                .POST(BodyPublishers.ofString(job.body()))
                .build();
    }

    /** The timeout covers the whole answer; the one in the request would stop at its headers. */
    private HttpResponse<Void> exchange(HttpRequest request)
            throws InterruptedException, ExecutionException, TimeoutException {
        CompletableFuture<HttpResponse<Void>> response = client.sendAsync(request, BodyHandlers.discarding());
        try {
            return response.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } finally {
            response.cancel(true);
        }
    }

    private static Duration retryAfter(HttpResponse<Void> response) {
        return response.headers().firstValue("Retry-After")
                .filter(value -> value.matches("\\d{1,9}"))
                .map(value -> Duration.ofSeconds(Long.parseLong(value)))
                .orElse(null);
    }

    private static DeliveryResult failure(String error, long start) {
        return new DeliveryResult(null, error, null, since(start));
    }

    private static Duration since(long start) {
        return Duration.ofNanos(System.nanoTime() - start);
    }
}
