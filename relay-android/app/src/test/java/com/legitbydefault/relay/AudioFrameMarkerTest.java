package com.legitbydefault.relay;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class AudioFrameMarkerTest {
    @Test public void recognizesExactAndLaterPlaybackPositions() {
        assertTrue(AudioFrameMarker.hasReached(100, 100));
        assertTrue(AudioFrameMarker.hasReached(125, 100));
    }

    @Test public void rejectsPositionsBeforeTheMarker() {
        assertFalse(AudioFrameMarker.hasReached(99, 100));
        assertFalse(AudioFrameMarker.hasReached(0xFFFFFFE0, 0xFFFFFFF0));
    }

    @Test public void handlesUnsignedCounterWraparound() {
        assertTrue(AudioFrameMarker.hasReached(0x00000010, 0xFFFFFFF0));
        assertFalse(AudioFrameMarker.hasReached(0xFFFFFFE0, 0xFFFFFFF0));
    }
}
