package com.legitbydefault.relay;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class CwPlaybackLifecyclePolicyTest {
    @Test public void requeuesOnlyAnInterruptedManualId() {
        assertTrue(CwPlaybackLifecyclePolicy.shouldRequeueManual(true, false));
        assertFalse(CwPlaybackLifecyclePolicy.shouldRequeueManual(true, true));
        assertFalse(CwPlaybackLifecyclePolicy.shouldRequeueManual(false, false));
    }

    @Test public void advancesAutomaticScheduleOnlyAfterCompletedAutomaticId() {
        assertTrue(CwPlaybackLifecyclePolicy.shouldAdvanceAutomaticSchedule(true, true));
        assertFalse(CwPlaybackLifecyclePolicy.shouldAdvanceAutomaticSchedule(true, false));
        assertFalse(CwPlaybackLifecyclePolicy.shouldAdvanceAutomaticSchedule(false, true));
    }
}
