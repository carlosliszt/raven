package io.github.carlosliszt.raven;

import io.github.carlosliszt.raven.store.ActivityStore;
import io.github.carlosliszt.raven.store.MessageStore;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicLong;

@Component
class Maintenance {

    private static final Logger LOG = LoggerFactory.getLogger(Maintenance.class);

    private final MessageStore messages;
    private final ActivityStore activity;
    private final RavenProperties properties;
    private final AtomicLong pending;
    private final AtomicLong failed;

    Maintenance(MessageStore messages, ActivityStore activity, RavenProperties properties, MeterRegistry metrics) {
        this.messages = messages;
        this.activity = activity;
        this.properties = properties;
        this.pending = metrics.gauge("raven.deliveries.pending", new AtomicLong());
        this.failed = metrics.gauge("raven.deliveries.failed", new AtomicLong());
    }

    @Scheduled(fixedDelayString = "5s")
    void measure() {
        pending.set(activity.count("PENDING"));
        failed.set(activity.count("FAILED"));
    }

    @Scheduled(fixedDelayString = "1h", initialDelayString = "1m")
    void deleteOldMessages() {
        int deleted = messages.deleteOlderThan(properties.retention());
        if (deleted > 0) LOG.info("Deleted {} old messages", deleted);
    }
}
