/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.adapter.in.worker;

import io.github.carlosliszt.raven.application.port.in.DeliverMessages;
import io.github.carlosliszt.raven.application.port.out.WorkSignal;
import io.github.carlosliszt.raven.config.RavenProperties;
import io.github.carlosliszt.raven.domain.delivery.DeliveryJob;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * Claims deliveries while there are free workers. On shutdown, waits for the ones being sent.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
@Component
class Dispatcher implements WorkSignal, SmartLifecycle {

    private static final Logger LOG = LoggerFactory.getLogger(Dispatcher.class);

    private final DeliverMessages deliveries;
    private final RavenProperties properties;
    private final Semaphore workers;
    private final Semaphore signal = new Semaphore(0);
    private ExecutorService executor;
    private Thread loop;
    private volatile boolean running;

    Dispatcher(DeliverMessages deliveries, RavenProperties properties) {
        this.deliveries = deliveries;
        this.properties = properties;
        this.workers = new Semaphore(properties.workers());
    }

    @Override
    public void wake() {
        signal.release();
    }

    @Override
    public synchronized void start() {
        if (running) return;
        running = true;
        executor = Executors.newFixedThreadPool(properties.workers());
        loop = new Thread(this::run, "dispatcher");
        loop.start();
    }

    @Override
    public synchronized void stop() {
        if (!running) return;
        running = false;
        loop.interrupt();
        try {
            loop.join();
            executor.shutdown();
            executor.awaitTermination(properties.timeout().toMillis() + 5000, TimeUnit.MILLISECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    private void run() {
        while (running) {
            try {
                if (!dispatch()) await();
            } catch (InterruptedException exception) {
                return;
            }
        }
    }

    private boolean dispatch() throws InterruptedException {
        workers.acquire();
        int free = 1 + workers.drainPermits();
        List<DeliveryJob> jobs = List.of();
        try {
            jobs = deliveries.claim(free);
        } catch (RuntimeException exception) {
            LOG.error("Could not claim deliveries", exception);
        } finally {
            workers.release(free - jobs.size());
        }
        jobs.forEach(job -> executor.execute(() -> deliver(job)));
        return !jobs.isEmpty();
    }

    private void await() throws InterruptedException {
        signal.tryAcquire(properties.pollInterval().toMillis(), TimeUnit.MILLISECONDS);
        signal.drainPermits();
    }

    private void deliver(DeliveryJob job) {
        try {
            deliveries.deliver(job);
        } catch (RuntimeException exception) {
            LOG.error("Delivery {} will be tried again when its lease ends", job.deliveryId(), exception);
        } finally {
            workers.release();
            wake();
        }
    }
}
