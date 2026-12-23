package io.github.carlosliszt.raven.application.port.out;

public interface WorkSignal {

    /** Makes the workers look for deliveries now instead of at the next poll. */
    void wake();
}
