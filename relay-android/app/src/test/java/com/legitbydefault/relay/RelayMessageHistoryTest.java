package com.legitbydefault.relay;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.Collections;

import org.junit.Test;

public class RelayMessageHistoryTest {
    @Test
    public void retainsNewestEntriesInExistingOrder() {
        assertEquals(Arrays.asList("newest", "middle"),
                RelayMessageHistory.retainNewest(Arrays.asList("newest", "middle", "oldest"), 2));
    }

    @Test
    public void duplicateOldestEntryDoesNotRemoveMatchingNewestEntry() {
        assertEquals(Arrays.asList("duplicate", "between"),
                RelayMessageHistory.retainNewest(Arrays.asList("duplicate", "between", "duplicate"), 2));
    }

    @Test
    public void handlesEmptyAndNonPositiveLimits() {
        assertEquals(Collections.emptyList(), RelayMessageHistory.retainNewest(Collections.emptyList(), 5));
        assertEquals(Collections.emptyList(), RelayMessageHistory.retainNewest(Arrays.asList("one"), 0));
        assertEquals(Collections.emptyList(), RelayMessageHistory.retainNewest(Arrays.asList("one"), -1));
    }

    @Test
    public void limitLargerThanHistoryKeepsAllEntries() {
        assertEquals(Arrays.asList("one", "two"),
                RelayMessageHistory.retainNewest(Arrays.asList("one", "two"), 10));
    }
}
