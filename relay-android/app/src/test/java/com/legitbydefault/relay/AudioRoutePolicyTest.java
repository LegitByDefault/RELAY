package com.legitbydefault.relay;

import org.junit.Test;
import static org.junit.Assert.*;

public class AudioRoutePolicyTest {
    private static final int WIRED_HEADSET = 1;
    private static final int WIRED_HEADPHONES = 2;
    private static final int USB_DEVICE = 3;
    private static final int USB_HEADSET = 4;
    private static final int USB_ACCESSORY = 6;
    private static final int BUILTIN = 5;

    @Test public void systemDefaultDoesNotForceADevice() {
        assertEquals(-1, AudioRoutePolicy.findDeviceIndex(
                new int[]{WIRED_HEADSET, USB_DEVICE}, AudioRoutePolicy.SYSTEM_DEFAULT,
                WIRED_HEADSET, WIRED_HEADPHONES, USB_DEVICE, USB_HEADSET, -1, BUILTIN));
    }

    @Test public void selectsWiredHeadsetOrHeadphones() {
        assertEquals(1, AudioRoutePolicy.findDeviceIndex(
                new int[]{BUILTIN, WIRED_HEADSET}, AudioRoutePolicy.WIRED_HEADSET,
                WIRED_HEADSET, WIRED_HEADPHONES, USB_DEVICE, USB_HEADSET, USB_ACCESSORY, BUILTIN));
        assertEquals(0, AudioRoutePolicy.findDeviceIndex(
                new int[]{WIRED_HEADPHONES}, AudioRoutePolicy.WIRED_HEADSET,
                WIRED_HEADSET, WIRED_HEADPHONES, USB_DEVICE, USB_HEADSET, USB_ACCESSORY, BUILTIN));
    }

    @Test public void selectsUsbAndBuiltInDevices() {
        assertEquals(1, AudioRoutePolicy.findDeviceIndex(
                new int[]{BUILTIN, USB_HEADSET}, AudioRoutePolicy.USB_AUDIO,
                WIRED_HEADSET, WIRED_HEADPHONES, USB_DEVICE, USB_HEADSET, USB_ACCESSORY, BUILTIN));
        assertEquals(0, AudioRoutePolicy.findDeviceIndex(
                new int[]{USB_ACCESSORY}, AudioRoutePolicy.USB_AUDIO,
                WIRED_HEADSET, WIRED_HEADPHONES, USB_DEVICE, USB_HEADSET, USB_ACCESSORY, BUILTIN));
        assertEquals(0, AudioRoutePolicy.findDeviceIndex(
                new int[]{BUILTIN, USB_DEVICE}, AudioRoutePolicy.PHONE_BUILT_IN,
                WIRED_HEADSET, WIRED_HEADPHONES, USB_DEVICE, USB_HEADSET, USB_ACCESSORY, BUILTIN));
    }

    @Test public void outputDeviceTypeMustMatchExplicitRoute() {
        assertTrue(AudioRoutePolicy.isOutputDeviceType(WIRED_HEADSET, AudioRoutePolicy.WIRED_HEADSET,
                WIRED_HEADPHONES, WIRED_HEADSET, USB_DEVICE, USB_HEADSET, USB_ACCESSORY, BUILTIN));
        assertTrue(AudioRoutePolicy.isOutputDeviceType(USB_ACCESSORY, AudioRoutePolicy.USB_AUDIO,
                WIRED_HEADPHONES, WIRED_HEADSET, USB_DEVICE, USB_HEADSET, USB_ACCESSORY, BUILTIN));
        assertTrue(AudioRoutePolicy.isOutputDeviceType(BUILTIN, AudioRoutePolicy.PHONE_BUILT_IN,
                WIRED_HEADPHONES, WIRED_HEADSET, USB_DEVICE, USB_HEADSET, USB_ACCESSORY, BUILTIN));
        assertFalse(AudioRoutePolicy.isOutputDeviceType(USB_DEVICE, AudioRoutePolicy.WIRED_HEADSET,
                WIRED_HEADPHONES, WIRED_HEADSET, USB_DEVICE, USB_HEADSET, USB_ACCESSORY, BUILTIN));
        assertFalse(AudioRoutePolicy.isOutputDeviceType(BUILTIN, AudioRoutePolicy.USB_AUDIO,
                WIRED_HEADPHONES, WIRED_HEADSET, USB_DEVICE, USB_HEADSET, USB_ACCESSORY, BUILTIN));
        assertTrue(AudioRoutePolicy.isOutputDeviceType(BUILTIN, AudioRoutePolicy.SYSTEM_DEFAULT,
                WIRED_HEADPHONES, WIRED_HEADSET, USB_DEVICE, USB_HEADSET, USB_ACCESSORY, BUILTIN));
    }

    @Test public void inputDeviceTypeMustMatchExplicitRoute() {
        assertTrue(AudioRoutePolicy.isInputDeviceType(WIRED_HEADSET, AudioRoutePolicy.WIRED_HEADSET,
                WIRED_HEADSET, USB_DEVICE, USB_HEADSET, USB_ACCESSORY, BUILTIN));
        assertTrue(AudioRoutePolicy.isInputDeviceType(USB_ACCESSORY, AudioRoutePolicy.USB_AUDIO,
                WIRED_HEADSET, USB_DEVICE, USB_HEADSET, USB_ACCESSORY, BUILTIN));
        assertTrue(AudioRoutePolicy.isInputDeviceType(BUILTIN, AudioRoutePolicy.PHONE_BUILT_IN,
                WIRED_HEADSET, USB_DEVICE, USB_HEADSET, USB_ACCESSORY, BUILTIN));
        assertFalse(AudioRoutePolicy.isInputDeviceType(USB_DEVICE, AudioRoutePolicy.WIRED_HEADSET,
                WIRED_HEADSET, USB_DEVICE, USB_HEADSET, USB_ACCESSORY, BUILTIN));
        assertFalse(AudioRoutePolicy.isInputDeviceType(BUILTIN, AudioRoutePolicy.USB_AUDIO,
                WIRED_HEADSET, USB_DEVICE, USB_HEADSET, USB_ACCESSORY, BUILTIN));
        assertTrue(AudioRoutePolicy.isInputDeviceType(BUILTIN, AudioRoutePolicy.SYSTEM_DEFAULT,
                WIRED_HEADSET, USB_DEVICE, USB_HEADSET, USB_ACCESSORY, BUILTIN));
    }

    @Test public void activeRouteMustMatchExactSelectedDevice() {
        assertTrue(AudioRoutePolicy.matchesSelectedDevice(42, 42));
        assertFalse(AudioRoutePolicy.matchesSelectedDevice(43, 42));
        assertFalse(AudioRoutePolicy.matchesSelectedDevice(42, -1));
    }

    @Test public void missingOrUnknownRouteFallsBackToSystemRouting() {
        assertEquals(-1, AudioRoutePolicy.findDeviceIndex(
                new int[]{BUILTIN}, AudioRoutePolicy.WIRED_HEADSET,
                WIRED_HEADSET, WIRED_HEADPHONES, USB_DEVICE, USB_HEADSET, USB_ACCESSORY, BUILTIN));
        assertEquals(-1, AudioRoutePolicy.findDeviceIndex(
                new int[]{WIRED_HEADSET}, 99,
                WIRED_HEADSET, WIRED_HEADPHONES, USB_DEVICE, USB_HEADSET, USB_ACCESSORY, BUILTIN));
    }
}
