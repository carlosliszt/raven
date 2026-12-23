package io.github.carlosliszt.raven.delivery;

import io.github.carlosliszt.raven.RavenProperties;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/** Claims deliveries while there are free workers. On shutdown, waits for the ones being sent. */
@Component
public class Dispatcher implements SmartLifecycle {

    private static final Logger LOG = LoggerFactory.getLogger(Dispatcher.class);

    private final DeliveryQueue queue;
    private final Sender sender;
    private final RavenProperties properties;
    private final Semaphore workers;
    private final Semaphore signal = new Semaphore(0);
    private final Timer successes;
    private final Timer failures;
    private final Timer latency;
    private ExecutorService executor;
    private Thread loop;
    private volatile boolean running;

    Dispatcher(DeliveryQueue queue, Sender sender, RavenProperties properties, MeterRegistry metrics) {
        this.queue = queue;
        this.sender = sender;
        this.properties = properties;
        this.workers = new Semaphore(properties.workers());
        this.successes = metrics.timer("raven.attempts", "outcome", "success");
        this.failures = metrics.timer("raven.attempts", "outcome", "failure");
        this.latency = Timer.builder("raven.delivery.latency")
                .description("Time from a message being accepted to its delivery")
                .publishPercentileHistogram()
                .maximumExpectedValue(Duration.ofHours(6))
                .register(metrics);
    }

    /** Looks for work now instead of at the next poll. */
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
        List<Job> jobs = List.of();
        try {
            jobs = queue.claim(free);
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

    private void deliver(Job job) {
        try {
            Result result = sender.send(job);
            queue.complete(job, result);
            (result.success() ? successes : failures).record(result.duration());
            if (result.success()) latency.record(Duration.between(job.createdAt(), Instant.now()));
        } catch (RuntimeException exception) {
            LOG.error("Delivery {} will be tried again when its lease ends", job.deliveryId(), exception);
        } finally {
            workers.release();
            wake();
        }
    }
}
