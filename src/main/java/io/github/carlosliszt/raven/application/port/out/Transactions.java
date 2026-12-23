package io.github.carlosliszt.raven.application.port.out;

import java.util.function.Supplier;

public interface Transactions {

    <T> T run(Supplier<T> work);

    default void execute(Runnable work) {
        run(() -> {
            work.run();
            return null;
        });
    }
}
