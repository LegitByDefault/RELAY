package com.legitbydefault.relay;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import org.junit.Test;

public class RepeaterDuplicateCacheTest {
    private static byte[] call(String value) {
        return value.getBytes(StandardCharsets.US_ASCII);
    }

    private static byte[] payload(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }

    @Test public void suppressesSameCallsignAndPayloadWithinWindow() {
        RepeaterDuplicateCache cache = new RepeaterDuplicateCache();
        assertTrue(cache.shouldForward(call("K6GWE"), payload("TEST"), 100, 30));
        assertFalse(cache.shouldForward(call("K6GWE"), payload("TEST"), 110, 30));
    }

    @Test public void allowsDifferentCallsignOrPayload() {
        RepeaterDuplicateCache cache = new RepeaterDuplicateCache();
        assertTrue(cache.shouldForward(call("K6GWE"), payload("TEST"), 100, 30));
        assertTrue(cache.shouldForward(call("W1ABC"), payload("TEST"), 101, 30));
        assertTrue(cache.shouldForward(call("K6GWE"), payload("OTHER"), 102, 30));
    }

    @Test public void allowsMessageAgainAfterDebounceExpires() {
        RepeaterDuplicateCache cache = new RepeaterDuplicateCache();
        assertTrue(cache.shouldForward(call("K6GWE"), payload("TEST"), 100, 30));
        assertTrue(cache.shouldForward(call("K6GWE"), payload("TEST"), 130, 30));
    }

    @Test public void zeroDebounceDisablesSuppressionAndClearsHistory() {
        RepeaterDuplicateCache cache = new RepeaterDuplicateCache();
        assertTrue(cache.shouldForward(call("K6GWE"), payload("TEST"), 100, 30));
        assertTrue(cache.shouldForward(call("K6GWE"), payload("TEST"), 101, 0));
        assertEquals(0, cache.sizeForTesting());
    }

    @Test public void cancelledPendingRepeatCanBeRetriedWithoutClearingOtherEntries() {
        RepeaterDuplicateCache cache = new RepeaterDuplicateCache();
        assertTrue(cache.shouldForward(call("K6GWE"), payload("TEST"), 100, 30));
        assertTrue(cache.shouldForward(call("W1ABC"), payload("OTHER"), 100, 30));
        cache.forget(call("K6GWE"), payload("TEST"));
        assertEquals(1, cache.sizeForTesting());
        assertFalse(cache.shouldForward(call("W1ABC"), payload("OTHER"), 101, 30));
        assertTrue(cache.shouldForward(call("K6GWE"), payload("TEST"), 101, 30));
    }

    @Test public void rejectsNullAndOversizedProtocolFieldsWithoutCachingThem() {
        RepeaterDuplicateCache cache = new RepeaterDuplicateCache();
        assertFalse(cache.shouldForward(null, payload("TEST"), 100, 30));
        assertFalse(cache.shouldForward(call("K6GWE"), null, 100, 30));
        assertFalse(cache.shouldForward(new byte[11], payload("TEST"), 100, 30));
        assertFalse(cache.shouldForward(call("K6GWE"), new byte[171], 100, 30));
        assertEquals(0, cache.sizeForTesting());
        cache.forget(null, payload("TEST"));
        cache.forget(call("K6GWE"), new byte[171]);
        assertEquals(0, cache.sizeForTesting());
    }

    @Test public void cacheRemainsBoundedUnderUniqueTraffic() {
        RepeaterDuplicateCache cache = new RepeaterDuplicateCache();
        for (int i = 0; i < 200; i++) {
            assertTrue(cache.shouldForward(call("K" + i), payload("M" + i), i, 300));
        }
        assertEquals(128, cache.sizeForTesting());
    }
    @Test public void zeroDebounceAllowsEveryDuplicateAndKeepsNoHistory() {
        RepeaterDuplicateCache cache = new RepeaterDuplicateCache();
        assertTrue(cache.shouldForward(call("K6GWE"), payload("TEST"), 100, 0));
        assertTrue(cache.shouldForward(call("K6GWE"), payload("TEST"), 101, 0));
        assertTrue(cache.shouldForward(call("K6GWE"), payload("TEST"), 102, 0));
        assertEquals(0, cache.sizeForTesting());
    }

    @Test public void oldestEntryIsEvictedWhenBoundIsReached() {
        RepeaterDuplicateCache cache = new RepeaterDuplicateCache();
        assertTrue(cache.shouldForward(call("K6GWE"), payload("FIRST"), 100, 300));
        for (int i = 0; i < 128; i++) {
            assertTrue(cache.shouldForward(call("W" + i), payload("M" + i), 101 + i, 300));
        }
        assertEquals(128, cache.sizeForTesting());
        // The first item was evicted; a still-cached newest item remains suppressed.
        assertTrue(cache.shouldForward(call("K6GWE"), payload("FIRST"), 300, 300));
        assertFalse(cache.shouldForward(call("W127"), payload("M127"), 300, 300));
    }

    @Test public void fixedWidthProtocolFieldsCompareEqualWhenTrailingZerosAreOmitted() {
        RepeaterDuplicateCache cache = new RepeaterDuplicateCache();
        byte[] paddedCall = new byte[10];
        byte[] paddedPayload = new byte[170];
        System.arraycopy(call("K6GWE"), 0, paddedCall, 0, 5);
        System.arraycopy(payload("TEST"), 0, paddedPayload, 0, 4);
        assertTrue(cache.shouldForward(paddedCall, paddedPayload, 100, 30));
        assertFalse(cache.shouldForward(call("K6GWE"), payload("TEST"), 101, 30));
    }

    @Test public void clockRollbackExpiresOldEntryInsteadOfSuppressingIndefinitely() {
        RepeaterDuplicateCache cache = new RepeaterDuplicateCache();
        assertTrue(cache.shouldForward(call("K6GWE"), payload("TEST"), 100, 30));
        assertTrue(cache.shouldForward(call("K6GWE"), payload("TEST"), 90, 30));
    }

    @Test public void forgetOnlyRemovesMatchingFixedWidthPacket() {
        RepeaterDuplicateCache cache = new RepeaterDuplicateCache();
        assertTrue(cache.shouldForward(call("K6GWE"), payload("ONE"), 100, 30));
        assertTrue(cache.shouldForward(call("K6GWE"), payload("TWO"), 100, 30));
        cache.forget(call("K6GWE"), payload("ONE"));
        assertTrue(cache.shouldForward(call("K6GWE"), payload("ONE"), 101, 30));
        assertFalse(cache.shouldForward(call("K6GWE"), payload("TWO"), 101, 30));
    }

}
