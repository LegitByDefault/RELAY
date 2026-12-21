package com.legitbydefault.relay;

import static org.junit.Assert.*;
import org.junit.Test;

public class CallsignPolicyTest {
    @Test public void formatLockAcceptsCommonHamAndGmrsFormats() {
        assertNull(CallsignPolicy.validationError("KL4RCS", false));
        assertNull(CallsignPolicy.validationError("RGUE582", false));
    }

    @Test public void formatLockRejectsCustomIdentifiers() {
        assertNotNull(CallsignPolicy.validationError("FIELD1", false));
        assertNotNull(CallsignPolicy.validationError("NODE7", false));
    }

    @Test public void openModeAllowsCustomAlphanumericIdentifiers() {
        assertNull(CallsignPolicy.validationError("FIELD1", true));
        assertNull(CallsignPolicy.validationError("NODE7", true));
    }

    @Test public void bothModesRespectTheModemCharacterAndLengthLimits() {
        for (boolean open : new boolean[] {false, true}) {
            assertNotNull(CallsignPolicy.validationError("ABCDEFGHIJ", open));
            assertNotNull(CallsignPolicy.validationError("K6GWE/P", open));
            assertNotNull(CallsignPolicy.validationError("", open));
        }
    }
}
