package io.github.carlosliszt.raven.delivery;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeliveryRulesTest {

    /** Example published by Standard Webhooks. */
    @Test
    void signsLikeStandardWebhooks() {
        assertEquals("v1,g0hM9SsE+OTPJTGt/tmIKtSyZlE3uFJELVlNIOLJ1OE=",
                Signer.sign("whsec_MfKQ9r8GKYqrTwjUPD8ILPZIo2LaLaSw", "msg_p5jXN8AQM9LWM0D4loKWxJek", 1614265330,
                        "{\"test\": 2432232314}"));
    }

    @Test
    void waitsLongerAfterEachFailure() {
        Duration base = Duration.ofSeconds(1), max = Duration.ofSeconds(10);
        for (int i = 0; i < 200; i++) {
            assertBetween(500, 1000, Backoff.delay(1, base, max));
            assertBetween(2000, 4000, Backoff.delay(3, base, max));
            assertBetween(5000, 10000, Backoff.delay(1000, base, max));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"127.0.0.1", "0.0.0.0", "10.1.2.3", "172.16.0.1", "192.168.0.1", "169.254.169.254",
            "100.64.0.1", "192.0.0.8", "198.19.0.1", "224.0.0.1", "255.255.255.255", "::1", "::", "fe80::1", "fd00::1",
            "::ffff:127.0.0.1", "64:ff9b::7f00:1", "2002:7f00:1::"})
    void internalAddressesAreNotPublic(String address) throws UnknownHostException {
        assertFalse(AddressGuard.isPublic(InetAddress.getByName(address)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.1.1.1", "100.128.0.1", "172.32.0.1", "198.20.0.1", "2606:4700:4700::1111"})
    void otherAddressesArePublic(String address) throws UnknownHostException {
        assertTrue(AddressGuard.isPublic(InetAddress.getByName(address)));
    }

    private static void assertBetween(long min, long max, Duration delay) {
        assertTrue(delay.toMillis() >= min && delay.toMillis() <= max, delay.toString());
    }
}
