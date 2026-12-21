package com.legitbydefault.relay;

/** Wrap-safe comparison for AudioTrack's unsigned 32-bit playback frame counter. */
final class AudioFrameMarker {
    private AudioFrameMarker() { }

    static boolean hasReached(int currentPosition, int targetPosition) {
        long current = currentPosition & 0xFFFFFFFFL;
        long target = targetPosition & 0xFFFFFFFFL;
        long elapsed = (current - target) & 0xFFFFFFFFL;
        // A single audio transmission is always shorter than half the counter range.
        return elapsed < 0x80000000L;
    }
}
