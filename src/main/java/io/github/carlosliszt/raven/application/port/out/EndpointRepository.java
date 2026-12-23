package io.github.carlosliszt.raven.application.port.out;

import io.github.carlosliszt.raven.domain.endpoint.Endpoint;
import io.github.carlosliszt.raven.domain.endpoint.EndpointStatus;

import java.util.List;
import java.util.Optional;

public interface EndpointRepository {

    void save(Endpoint endpoint, String secret);

    List<EndpointStatus> list();

    Optional<EndpointStatus> find(String id);

    /** Also forgets its failures. Returns whether the endpoint exists. */
    boolean setEnabled(String id, boolean enabled);

    boolean delete(String id);
}
