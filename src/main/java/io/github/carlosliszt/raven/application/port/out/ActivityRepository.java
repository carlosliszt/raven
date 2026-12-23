package io.github.carlosliszt.raven.application.port.out;

import io.github.carlosliszt.raven.domain.activity.ActivitySecond;
import io.github.carlosliszt.raven.domain.activity.Attempt;

import java.util.List;

public interface ActivityRepository {

    List<ActivitySecond> lastSeconds(int seconds);

    List<Attempt> latestAttempts(int limit);
}
