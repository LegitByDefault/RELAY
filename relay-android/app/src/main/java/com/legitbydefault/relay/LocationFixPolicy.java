package com.legitbydefault.relay;

/** Quality and freshness rules for locations inserted into transmitted messages. */
final class LocationFixPolicy {
    static final long MAX_AGE_MS = 120_000L;
    static final float MAX_ACCURACY_METERS = 100.0f;

    private LocationFixPolicy() { }

    static boolean isUsable(long fixTimeMs, float accuracyMeters, long nowMs) {
        if (fixTimeMs <= 0L || fixTimeMs > nowMs) return false;
        if (nowMs - fixTimeMs > MAX_AGE_MS) return false;
        return accuracyMeters >= 0.0f
                && accuracyMeters <= MAX_ACCURACY_METERS
                && !Float.isNaN(accuracyMeters)
                && !Float.isInfinite(accuracyMeters);
    }

    static boolean isBetter(float candidateAccuracy, long candidateTime,
                            float currentAccuracy, long currentTime) {
        if (candidateAccuracy < 0.0f || Float.isNaN(candidateAccuracy)
                || Float.isInfinite(candidateAccuracy)) return false;
        if (currentAccuracy < 0.0f || Float.isNaN(currentAccuracy)
                || Float.isInfinite(currentAccuracy)) return true;
        if (candidateAccuracy < currentAccuracy) return true;
        return Float.compare(candidateAccuracy, currentAccuracy) == 0
                && candidateTime > currentTime;
    }
}
