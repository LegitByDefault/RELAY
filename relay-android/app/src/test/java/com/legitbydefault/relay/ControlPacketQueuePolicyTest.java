package com.legitbydefault.relay;

import static org.junit.Assert.*;
import org.junit.Test;

public class ControlPacketQueuePolicyTest {
    @Test public void restoresPacketWhenQueueIsEmpty() {
        assertTrue(ControlPacketQueuePolicy.shouldPrepend(null, new byte[]{1, 2}));
    }

    @Test public void doesNotDuplicateAlreadyQueuedHead() {
        assertFalse(ControlPacketQueuePolicy.shouldPrepend(
                new byte[]{1, 2}, new byte[]{1, 2}));
    }

    @Test public void restoresDifferentInterruptedPacketAheadOfQueue() {
        assertTrue(ControlPacketQueuePolicy.shouldPrepend(
                new byte[]{3, 4}, new byte[]{1, 2}));
    }

    @Test public void ignoresNullInterruptedPacket() {
        assertFalse(ControlPacketQueuePolicy.shouldPrepend(null, null));
    }
}
