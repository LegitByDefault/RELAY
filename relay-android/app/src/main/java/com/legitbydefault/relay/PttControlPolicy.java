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

    static boolean requiresUsbSerial(int mode) {
        return mode == USB_RTS || mode == USB_DTR;
    }

    static boolean canTransmit(int mode, boolean usbSerialConnected) {
        return !requiresUsbSerial(mode) || usbSerialConnected;
    }
}
