package io.github.carlosliszt.raven.store;

import java.util.UUID;

final class Ids {

    private Ids() {
    }

    static String create(String prefix) {
        return prefix + "_" + UUID.randomUUID().toString().replace("-", "");
    }
}
