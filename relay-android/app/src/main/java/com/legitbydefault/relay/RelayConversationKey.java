package com.legitbydefault.relay;

import java.util.Locale;

/** Canonical conversation key for a radio callsign. */
final class RelayConversationKey {
    private RelayConversationKey() {}

    static String normalize(String callsign) {
        return callsign == null ? "" : callsign.trim().toUpperCase(Locale.US);
    }
}
