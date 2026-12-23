package io.github.carlosliszt.raven.web;

import io.github.carlosliszt.raven.store.ActivityStore;
import io.github.carlosliszt.raven.store.ActivityStore.Attempt;
import io.github.carlosliszt.raven.store.ActivityStore.Second;
import io.github.carlosliszt.raven.store.Endpoint;
import io.github.carlosliszt.raven.store.EndpointStore;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
class StatusController {

    private static final int SECONDS = 60;
    private static final int ATTEMPTS = 14;

    private final EndpointStore endpoints;
    private final ActivityStore activity;

    record Status(List<Endpoint> endpoints, List<Second> seconds, List<Attempt> attempts) {
    }

    StatusController(EndpointStore endpoints, ActivityStore activity) {
        this.endpoints = endpoints;
        this.activity = activity;
    }

    @GetMapping("/api/status")
    Status status() {
        return new Status(endpoints.list(), activity.lastSeconds(SECONDS), activity.latest(ATTEMPTS));
    }
}
