package io.github.carlosliszt.raven.web;

import io.github.carlosliszt.raven.delivery.AddressGuard;
import io.github.carlosliszt.raven.delivery.DeliveryQueue;
import io.github.carlosliszt.raven.delivery.Dispatcher;
import io.github.carlosliszt.raven.delivery.Signer;
import io.github.carlosliszt.raven.store.Endpoint;
import io.github.carlosliszt.raven.store.EndpointStore;
import io.github.carlosliszt.raven.store.Message.Delivery;
import io.github.carlosliszt.raven.store.MessageStore;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.net.UnknownHostException;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/endpoints")
class EndpointController {

    private static final int MAX_LISTED = 100;

    private final EndpointStore endpoints;
    private final MessageStore messages;
    private final DeliveryQueue queue;
    private final Dispatcher dispatcher;
    private final AddressGuard guard;

    record NewEndpoint(String url, String description, List<String> events) {
    }

    /**
     * @param secret signs the requests; it is not shown again
     */
    record CreatedEndpoint(Endpoint endpoint, String secret) {
    }

    EndpointController(EndpointStore endpoints, MessageStore messages, DeliveryQueue queue, Dispatcher dispatcher,
                       AddressGuard guard) {
        this.endpoints = endpoints;
        this.messages = messages;
        this.queue = queue;
        this.dispatcher = dispatcher;
        this.guard = guard;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    CreatedEndpoint create(@RequestBody NewEndpoint request) {
        checkUrl(request.url());
        List<String> events = request.events() == null ? List.of() : request.events();
        if (events.stream().anyMatch(event -> event == null || event.isBlank())) throw invalid("events can't be blank");
        String description = request.description() == null ? "" : request.description();
        String secret = Signer.newSecret();
        return new CreatedEndpoint(endpoints.create(request.url(), description, events, secret), secret);
    }

    @GetMapping
    List<Endpoint> list() {
        return endpoints.list();
    }

    @GetMapping("/{id}")
    Endpoint get(@PathVariable String id) {
        return endpoints.find(id).orElseThrow(EndpointController::notFound);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable String id) {
        if (!endpoints.delete(id)) throw notFound();
    }

    @PostMapping("/{id}/disable")
    Endpoint disable(@PathVariable String id) {
        if (!endpoints.setEnabled(id, false)) throw notFound();
        return get(id);
    }

    @PostMapping("/{id}/enable")
    Endpoint enable(@PathVariable String id) {
        if (!endpoints.setEnabled(id, true)) throw notFound();
        queue.releaseWaiting(id);
        dispatcher.wake();
        return get(id);
    }

    @GetMapping("/{id}/failed")
    List<Delivery> failed(@PathVariable String id) {
        get(id);
        return messages.failed(id, MAX_LISTED);
    }

    @PostMapping("/{id}/retry")
    Map<String, Integer> retry(@PathVariable String id) {
        get(id);
        int retried = messages.retryFailed(id);
        dispatcher.wake();
        return Map.of("retried", retried);
    }

    private void checkUrl(String text) {
        if (text == null) throw invalid("url is required");
        URI url;
        try {
            url = URI.create(text);
        } catch (IllegalArgumentException exception) {
            throw invalid("url is not valid");
        }
        boolean http = "http".equalsIgnoreCase(url.getScheme()) || "https".equalsIgnoreCase(url.getScheme());
        if (!http || url.getHost() == null || url.getUserInfo() != null) {
            throw invalid("url must be an http or https address without credentials");
        }
        try {
            if (!guard.allows(url.getHost())) throw invalid("url points to an internal address");
        } catch (UnknownHostException exception) {
            throw invalid("url has an unknown host");
        }
    }

    private static ResponseStatusException invalid(String reason) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, reason);
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown endpoint");
    }
}
