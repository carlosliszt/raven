package io.github.carlosliszt.raven.adapter.out.http;

import io.github.carlosliszt.raven.application.port.out.HostChecker;
import io.github.carlosliszt.raven.config.RavenProperties;
import io.github.carlosliszt.raven.domain.endpoint.PublicAddress;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.UnknownHostException;

@Component
class AddressGuard implements HostChecker {

    private final boolean allowPrivate;

    AddressGuard(RavenProperties properties) {
        allowPrivate = properties.allowPrivateAddresses();
    }

    @Override
    public boolean allows(String host) throws UnknownHostException {
        if (allowPrivate) return true;
        for (InetAddress address : InetAddress.getAllByName(host)) {
            if (!PublicAddress.matches(address)) return false;
        }
        return true;
    }
}
