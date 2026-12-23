package io.github.carlosliszt.raven.application.port.in;

public interface RunMaintenance {

    void measureBacklog();

    /** Returns how many messages were deleted. */
    int deleteOldMessages();
}
