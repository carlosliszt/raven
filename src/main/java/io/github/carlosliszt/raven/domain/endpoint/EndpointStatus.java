package io.github.carlosliszt.raven.domain.endpoint;

/**
 * @param paused  whether it is being probed after failing repeatedly
 * @param pending deliveries waiting
 * @param failed  deliveries that ran out of attempts
 */
public record EndpointStatus(Endpoint endpoint, boolean paused, int pending, int failed) {
}
