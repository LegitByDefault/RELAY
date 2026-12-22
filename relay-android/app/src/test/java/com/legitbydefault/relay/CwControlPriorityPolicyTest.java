package com.legitbydefault.relay;

import org.junit.Test;
import static org.junit.Assert.*;

public class CwControlPriorityPolicyTest {
    @Test public void pendingAcknowledgementTakesPriorityOverManualAndAutomaticId() {
        assertFalse(CwControlPriorityPolicy.shouldStartCwId(true, false, true, true, false));
    }

    @Test public void queuedRetryTakesPriorityOverCwId() {
        assertFalse(CwControlPriorityPolicy.shouldStartCwId(false, true, true, true, false));
    }

    @Test public void newlyDueDeliveryRetryTakesPriorityBeforeRetryQueueIsBuilt() {
        assertFalse(CwControlPriorityPolicy.shouldStartCwId(false, false, true, true, true));
    }

    @Test public void startsManualIdWhenNoDeliveryControlIsWaiting() {
        assertTrue(CwControlPriorityPolicy.shouldStartCwId(false, false, true, false, false));
    }

    @Test public void startsAutomaticIdWhenDueAndControlQueueIsEmpty() {
        assertTrue(CwControlPriorityPolicy.shouldStartCwId(false, false, false, true, false));
    }

    @Test public void doesNotStartUnrequestedOrNotYetDueAutomaticId() {
        assertFalse(CwControlPriorityPolicy.shouldStartCwId(false, false, false, false, false));
    }
}
