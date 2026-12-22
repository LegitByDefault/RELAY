package com.legitbydefault.relay;

/** Prevents routine retry scans from postponing an earlier scheduled wake-up. */
final class DeliveryRetrySchedulePolicy {
    private DeliveryRetrySchedulePolicy() { }

    static boolean shouldReplace(long existingDeadlineUptime, long requestedDeadlineUptime) {
        return existingDeadlineUptime <= 0L || requestedDeadlineUptime < existingDeadlineUptime;
    }
}
