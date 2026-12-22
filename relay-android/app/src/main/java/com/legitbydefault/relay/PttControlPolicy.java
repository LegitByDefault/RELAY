package com.legitbydefault.relay;

/** Pure PTT mode and polarity policy. */
final class PttControlPolicy {
    static final int OFF = 0;
    static final int USB_RTS = 1;
    static final int USB_DTR = 2;

    private PttControlPolicy() { }

    static boolean lineValue(boolean transmitting, boolean activeHigh) {
        return transmitting == activeHigh;
    }

    static boolean isSupportedMode(int mode) {
        return mode == OFF || mode == USB_RTS || mode == USB_DTR;
    }

    /** Invalid persisted values fail safe to the default manual-PTT/VOX mode. */
    static int normalizeMode(int mode) {
        return isSupportedMode(mode) ? mode : OFF;
    }

    static boolean requiresUsbSerial(int mode) {
        return mode == USB_RTS || mode == USB_DTR;
    }

    static boolean canTransmit(int mode, boolean usbSerialConnected) {
        return isSupportedMode(mode) && (!requiresUsbSerial(mode) || usbSerialConnected);
    }
}
