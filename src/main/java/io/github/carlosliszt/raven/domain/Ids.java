package io.github.carlosliszt.raven.domain;

import java.util.UUID;

public final class Ids {

    private Ids() {
    }

    public static String create(String prefix) {
        return prefix + "_" + UUID.randomUUID().toString().replace("-", "");
    }
}
