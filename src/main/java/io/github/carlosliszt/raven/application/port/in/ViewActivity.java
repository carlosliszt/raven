package io.github.carlosliszt.raven.application.port.in;

import io.github.carlosliszt.raven.domain.activity.ActivitySecond;
import io.github.carlosliszt.raven.domain.activity.Attempt;

import java.util.List;

public interface ViewActivity {

    /** One entry per second, oldest first, without the current one. */
    List<ActivitySecond> lastSeconds(int seconds);

    List<Attempt> latestAttempts(int limit);
}
