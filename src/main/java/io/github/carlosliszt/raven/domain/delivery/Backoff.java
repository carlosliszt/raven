package io.github.carlosliszt.raven.domain.delivery;

import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;

public final class Backoff {

    private Backoff() {
    }

    /** Doubles after each failure. Half of it is random, so failed deliveries don't all come back together. */
    public static Duration delay(int failures, Duration base, Duration max) {
        long limit = Math.max(2, max.toMillis());
        long delay = Math.max(2, base.toMillis());
        for (int i = 1; i < failures && delay < limit; i++) delay *= 2;
        delay = Math.min(delay, limit);
        return Duration.ofMillis(delay / 2 + ThreadLocalRandom.current().nextLong(delay / 2 + 1));
    }
}
