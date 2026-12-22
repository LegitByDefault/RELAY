package com.legitbydefault.relay;

/** Decisions for interrupted versus fully played CW transmissions. */
final class CwPlaybackLifecyclePolicy {
    private CwPlaybackLifecyclePolicy() { }

    static boolean shouldRequeueManual(boolean activeManual, boolean playbackMarkerReached) {
        return activeManual && !playbackMarkerReached;
    }

    static boolean shouldAdvanceAutomaticSchedule(boolean automaticEnabled, boolean playbackMarkerReached) {
        return automaticEnabled && playbackMarkerReached;
    }
}
