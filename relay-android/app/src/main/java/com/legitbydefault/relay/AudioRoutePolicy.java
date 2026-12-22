package com.legitbydefault.relay;

/** Pure selection policy for explicit Android audio-device route preferences. */
final class AudioRoutePolicy {
    static final int SYSTEM_DEFAULT = 0;
    static final int WIRED_HEADSET = 1;
    static final int USB_AUDIO = 2;
    static final int PHONE_BUILT_IN = 3;

    private AudioRoutePolicy() { }

    /** Returns whether an Android sink device type belongs to the requested output class. */
    static boolean isOutputDeviceType(int deviceType, int route,
            int wiredHeadphones, int wiredHeadset,
            int usbDevice, int usbHeadset, int usbAccessory, int builtInSpeaker) {
        switch (route) {
            case WIRED_HEADSET:
                return deviceType == wiredHeadphones || deviceType == wiredHeadset;
            case USB_AUDIO:
                return deviceType == usbDevice || deviceType == usbHeadset || deviceType == usbAccessory;
            case PHONE_BUILT_IN:
                return deviceType == builtInSpeaker;
            case SYSTEM_DEFAULT:
                return true;
            default:
                return false;
        }
    }

    /** Returns whether an Android source device type belongs to the requested input class. */
    static boolean isInputDeviceType(int deviceType, int route,
            int wiredHeadset, int usbDevice, int usbHeadset, int usbAccessory, int builtInMic) {
        switch (route) {
            case WIRED_HEADSET:
                return deviceType == wiredHeadset;
            case USB_AUDIO:
                return deviceType == usbDevice || deviceType == usbHeadset || deviceType == usbAccessory;
            case PHONE_BUILT_IN:
                return deviceType == builtInMic;
            case SYSTEM_DEFAULT:
                return true;
            default:
                return false;
        }
    }

    /** Returns true only when Android reports the exact selected sink device. */
    static boolean matchesSelectedDevice(int routedDeviceId, int selectedDeviceId) {
        return selectedDeviceId >= 0 && routedDeviceId == selectedDeviceId;
    }

    /**
     * Returns the first matching device index, or -1 when system routing should
     * be used or the requested device class is not currently connected.
     */
    static int findDeviceIndex(int[] deviceTypes, int route,
            int wiredPrimary, int wiredSecondary,
            int usbPrimary, int usbSecondary, int usbTertiary, int builtInType) {
        if (deviceTypes == null || route == SYSTEM_DEFAULT) return -1;
        int first = -1, second = -1;
        switch (route) {
            case WIRED_HEADSET:
                first = wiredPrimary;
                second = wiredSecondary;
                break;
            case USB_AUDIO:
                first = usbPrimary;
                second = usbSecondary;
                break;
            case PHONE_BUILT_IN:
                first = builtInType;
                break;
            default:
                return -1;
        }
        for (int i = 0; i < deviceTypes.length; i++) {
            if (deviceTypes[i] == first || (second >= 0 && deviceTypes[i] == second)
                    || (route == USB_AUDIO && deviceTypes[i] == usbTertiary)) return i;
        }
        return -1;
    }
}
