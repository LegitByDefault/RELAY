package com.legitbydefault.relay;

import static org.junit.Assert.*;
import org.junit.Test;

public class CallsignPolicyTest {
    @Test public void formatLockAcceptsCommonHamAndGmrsFormats() {
        assertTrue(CallsignPolicy.isValid("KL4RCS", false));
        assertTrue(CallsignPolicy.isValid("RGUE582", false));
    }

    @Test public void formatLockRejectsCustomIdentifiers() {
        assertFalse(CallsignPolicy.isValid("FIELD1", false));
        assertFalse(CallsignPolicy.isValid("NODE7", false));
    }

    @Test public void openModeAllowsCustomAlphanumericIdentifiers() {
        assertTrue(CallsignPolicy.isValid("FIELD1", true));
        assertTrue(CallsignPolicy.isValid("NODE7", true));
    }

    @Test public void bothModesRespectTheModemCharacterAndLengthLimits() {
        for (boolean open : new boolean[] {false, true}) {
            assertFalse(CallsignPolicy.isValid("ABCDEFGHIJ", open));
            assertFalse(CallsignPolicy.isValid("K6GWE/P", open));
            assertFalse(CallsignPolicy.isValid("K6 GWE", open));
            assertFalse(CallsignPolicy.isValid("", open));
            assertFalse(CallsignPolicy.isValid(null, open));
        }
    }
}
