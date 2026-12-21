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
