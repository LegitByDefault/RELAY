package com.legitbydefault.relay;

import org.junit.Test;
import static org.junit.Assert.*;

public class RelayReceiveCommitPolicyTest {
    private static final String ID = "BCDEFGHIJKLMNOPQRSTU";

    @Test public void persistsNewPacketImmediatelyAfterRememberingIt() {
        RelayReceiveDedupCache cache = new RelayReceiveDedupCache();
        final boolean[] persisted = {false};
        boolean accepted = RelayReceiveCommitPolicy.acceptAndPersist(
                cache, "W1AW", ID, 1000L, () -> {
                    persisted[0] = true;
                    assertTrue(cache.isDuplicateOrRemember("W1AW", ID, 1001L));
                });
        assertTrue(accepted);
        assertTrue(persisted[0]);
        assertEquals(1, cache.size());
    }

    @Test public void duplicateDoesNotInvokePersistence() {
        RelayReceiveDedupCache cache = new RelayReceiveDedupCache();
        assertFalse(cache.isDuplicateOrRemember("W1AW", ID, 1000L));
        final boolean[] persisted = {false};
        boolean accepted = RelayReceiveCommitPolicy.acceptAndPersist(
                cache, "W1AW", ID, 1001L, () -> persisted[0] = true);
        assertFalse(accepted);
        assertFalse(persisted[0]);
        assertEquals(1, cache.size());
    }
}
