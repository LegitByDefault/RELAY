package com.legitbydefault.relay;

import org.junit.Test;
import static org.junit.Assert.*;

public class PttControlPolicyTest {
    @Test public void activeHighAssertsAndReleasesCorrectly() {
        assertTrue(PttControlPolicy.lineValue(true, true));
        assertFalse(PttControlPolicy.lineValue(false, true));
    }

    @Test public void activeLowAssertsAndReleasesCorrectly() {
        assertFalse(PttControlPolicy.lineValue(true, false));
        assertTrue(PttControlPolicy.lineValue(false, false));
    }

    @Test public void onlyUsbLineModesRequireSerialDevice() {
        assertFalse(PttControlPolicy.requiresUsbSerial(PttControlPolicy.OFF));
        assertTrue(PttControlPolicy.requiresUsbSerial(PttControlPolicy.USB_RTS));
        assertTrue(PttControlPolicy.requiresUsbSerial(PttControlPolicy.USB_DTR));
        assertFalse(PttControlPolicy.requiresUsbSerial(99));
    }

    @Test public void unsupportedPersistedModesFallBackToManualPtt() {
        assertEquals(PttControlPolicy.OFF, PttControlPolicy.normalizeMode(-1));
        assertEquals(PttControlPolicy.OFF, PttControlPolicy.normalizeMode(99));
        assertEquals(PttControlPolicy.USB_RTS, PttControlPolicy.normalizeMode(PttControlPolicy.USB_RTS));
        assertEquals(PttControlPolicy.USB_DTR, PttControlPolicy.normalizeMode(PttControlPolicy.USB_DTR));
        assertFalse(PttControlPolicy.canTransmit(99, true));
    }

    @Test public void selectedUsbPttBlocksTransmitUntilDeviceIsConnected() {
        assertTrue(PttControlPolicy.canTransmit(PttControlPolicy.OFF, false));
        assertFalse(PttControlPolicy.canTransmit(PttControlPolicy.USB_RTS, false));
        assertFalse(PttControlPolicy.canTransmit(PttControlPolicy.USB_DTR, false));
        assertTrue(PttControlPolicy.canTransmit(PttControlPolicy.USB_RTS, true));
        assertTrue(PttControlPolicy.canTransmit(PttControlPolicy.USB_DTR, true));
    }
}
