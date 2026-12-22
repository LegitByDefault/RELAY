package com.legitbydefault.relay;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class RelayReceiveDedupCacheTest {
    private static final String ID = "ABCDEFGHIJKLMNOPQRST";

    @Test public void suppressesSameSenderAndMessageId() {
        RelayReceiveDedupCache cache = new RelayReceiveDedupCache();
        assertFalse(cache.isDuplicateOrRemember("W1AW", ID, 1000L));
        assertTrue(cache.isDuplicateOrRemember("w1aw", ID, 2000L));
        assertEquals(1, cache.size());
    }

    @Test public void sameIdFromDifferentSenderIsNotDuplicate() {
        RelayReceiveDedupCache cache = new RelayReceiveDedupCache();
        assertFalse(cache.isDuplicateOrRemember("W1AW", ID, 1000L));
        assertFalse(cache.isDuplicateOrRemember("K1ABC", ID, 1001L));
        assertEquals(2, cache.size());
    }

    @Test public void expiresOldEntries() {
        RelayReceiveDedupCache cache = new RelayReceiveDedupCache();
        assertFalse(cache.isDuplicateOrRemember("W1AW", ID, 1000L));
        assertFalse(cache.isDuplicateOrRemember("W1AW", ID, 1000L + RelayReceiveDedupCache.RETENTION_MS));
    }


    @Test public void duplicateSuppressionSurvivesSnapshotRestore() {
        RelayReceiveDedupCache original = new RelayReceiveDedupCache();
        assertFalse(original.isDuplicateOrRemember("W1AW", ID, 10_000L));
        RelayReceiveDedupCache restored = RelayReceiveDedupCache.restore(original.serialize(), 11_000L);
        assertTrue(restored.isDuplicateOrRemember("w1aw", ID, 11_000L));
        assertEquals(1, restored.size());
    }

    @Test public void restoreDropsExpiredAndMalformedEntries() {
        String saved = "W1AW," + ID + ",89999000\n"
                + "K1ABC," + ID + ",1000\n"
                + "BAD CALL," + ID + ",89999000\n"
                + "W1AW,INVALID,89999000";
        RelayReceiveDedupCache restored = RelayReceiveDedupCache.restore(saved, 90000000L);
        assertEquals(1, restored.size());
        assertTrue(restored.isDuplicateOrRemember("W1AW", ID, 90000001L));
    }

    @Test public void clockRollbackDoesNotEraseRecentDuplicateIds() {
        RelayReceiveDedupCache cache = new RelayReceiveDedupCache();
        assertFalse(cache.isDuplicateOrRemember("W1AW", ID, 100_000L));
        // A different packet arrives while the device clock is behind the
        // timestamp stored for the first packet. The first ID must remain seen.
        assertFalse(cache.isDuplicateOrRemember("K1ABC", "BCDEFGHIJKLMNOPQRSTU", 50_000L));
        assertTrue(cache.isDuplicateOrRemember("W1AW", ID, 50_001L));
        assertFalse(cache.isDuplicateOrRemember("W1AW", ID,
                50_000L + RelayReceiveDedupCache.RETENTION_MS));
    }

    @Test public void restoreRebasesFutureDatedEntriesToCurrentClock() {
        String saved = "W1AW," + ID + ",200000";
        RelayReceiveDedupCache restored = RelayReceiveDedupCache.restore(saved, 100_000L);
        assertTrue(restored.isDuplicateOrRemember("W1AW", ID, 100_001L));
        assertFalse(restored.isDuplicateOrRemember("W1AW", ID,
                100_000L + RelayReceiveDedupCache.RETENTION_MS));
    }

    @Test public void boundsCacheSize() {
        RelayReceiveDedupCache cache = new RelayReceiveDedupCache();
        String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
        for (int i = 0; i < RelayReceiveDedupCache.MAX_ENTRIES + 1; i++) {
            String id = "AAAAAAAAAAAAAAAAAA" + alphabet.charAt(i / 32) + alphabet.charAt(i % 32);
            cache.isDuplicateOrRemember("W1AW", id, 1000L + i);
        }
        assertEquals(RelayReceiveDedupCache.MAX_ENTRIES, cache.size());
    }
}
