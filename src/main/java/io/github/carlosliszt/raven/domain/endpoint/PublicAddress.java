/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.domain.endpoint;

import java.net.Inet4Address;
import java.net.InetAddress;

/**
 * Tells addresses on the internet from internal and reserved ones.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
public final class PublicAddress {

    private PublicAddress() {
    }

    public static boolean matches(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) return false;
        byte[] bytes = address.getAddress();
        int first = bytes[0] & 0xff, second = bytes[1] & 0xff;
        if (address instanceof Inet4Address) {
            boolean sharedOrTest = first == 100 && (second & 0xc0) == 64
                    || first == 192 && second == 0 && bytes[2] == 0
                    || first == 198 && (second & 0xfe) == 18;
            return first != 0 && first < 224 && !sharedOrTest;
        }
        // Only 2000::/3 is public, and 2002::/16 may carry an internal IPv4 address.
        return (first & 0xe0) == 0x20 && !(first == 0x20 && second == 0x02);
    }
}
