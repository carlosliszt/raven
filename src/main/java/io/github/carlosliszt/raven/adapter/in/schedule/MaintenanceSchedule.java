package io.github.carlosliszt.raven.adapter.in.schedule;

import io.github.carlosliszt.raven.application.port.in.RunMaintenance;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class MaintenanceSchedule {

    private static final Logger LOG = LoggerFactory.getLogger(MaintenanceSchedule.class);

    private final RunMaintenance maintenance;

    MaintenanceSchedule(RunMaintenance maintenance) {
        this.maintenance = maintenance;
    }

    @Scheduled(fixedDelayString = "5s")
    void measureBacklog() {
        maintenance.measureBacklog();
    }

    @Scheduled(fixedDelayString = "1h", initialDelayString = "1m")
    void deleteOldMessages() {
        int deleted = maintenance.deleteOldMessages();
        if (deleted > 0) LOG.info("Deleted {} old messages", deleted);
    }
}
