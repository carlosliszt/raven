package io.github.carlosliszt.raven.application.port.out;

import java.net.UnknownHostException;

/** Keeps endpoints from reaching the internal network through this service. */
public interface HostChecker {

    boolean allows(String host) throws UnknownHostException;
}
