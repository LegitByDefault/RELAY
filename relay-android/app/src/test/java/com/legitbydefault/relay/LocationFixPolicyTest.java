package com.legitbydefault.relay;

import org.junit.Test;
import static org.junit.Assert.*;

public class LocationFixPolicyTest {
    @Test public void rejectsStaleFutureAndUnknownAccuracy() {
        long now = 1_000_000L;
        assertFalse(LocationFixPolicy.isUsable(now - 120_001L, 5f, now));
        assertFalse(LocationFixPolicy.isUsable(now + 1L, 5f, now));
        assertFalse(LocationFixPolicy.isUsable(now, -1f, now));
        assertFalse(LocationFixPolicy.isUsable(now, 101f, now));
    }

    @Test public void acceptsFreshAccurateFix() {
        long now = 1_000_000L;
        assertTrue(LocationFixPolicy.isUsable(now - 30_000L, 12.5f, now));
        assertTrue(LocationFixPolicy.isUsable(now, 100f, now));
    }

    @Test public void prefersAccuracyBeforeRecency() {
        assertTrue(LocationFixPolicy.isBetter(4f, 900L, 20f, 999L));
        assertFalse(LocationFixPolicy.isBetter(20f, 999L, 4f, 900L));
        assertTrue(LocationFixPolicy.isBetter(4f, 901L, 4f, 900L));
    }
}
