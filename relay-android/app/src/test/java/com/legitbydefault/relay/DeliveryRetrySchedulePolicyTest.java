package com.legitbydefault.relay;

import static org.junit.Assert.*;
import org.junit.Test;

public class DeliveryRetrySchedulePolicyTest {
    @Test public void installsDeadlineWhenNoWakeupExists() {
        assertTrue(DeliveryRetrySchedulePolicy.shouldReplace(0L, 500L));
    }

    @Test public void earlierWakeupReplacesLaterOne() {
        assertTrue(DeliveryRetrySchedulePolicy.shouldReplace(900L, 500L));
    }

    @Test public void laterOrEqualWakeupCannotPostponeExistingOne() {
        assertFalse(DeliveryRetrySchedulePolicy.shouldReplace(500L, 900L));
        assertFalse(DeliveryRetrySchedulePolicy.shouldReplace(500L, 500L));
    }
}
