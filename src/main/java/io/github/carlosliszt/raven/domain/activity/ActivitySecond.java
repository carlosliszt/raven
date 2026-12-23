package io.github.carlosliszt.raven.domain.activity;

import java.time.Instant;

public record ActivitySecond(Instant at, int delivered, int failed) {
}
