package com.legitbydefault.relay;

import java.util.Locale;

/** Canonical conversation key for a radio callsign. */
final class RelayConversationKey {
    private RelayConversationKey() {}

    static String normalize(String callsign) {
        return callsign == null ? "" : callsign.trim().toUpperCase(Locale.US);
    }

    /**
     * Resolves the peer represented by a legacy, human-readable history row.
     * Direct-send and delivery-waiting rows identify the remote peer in their
     * status text; other rows use the callsign column. The timestamp and body
     * are deliberately not used as identity fields.
     */
    static String fromLog(String entry, String directPrefix, String waitingPrefix) {
        if (entry == null || entry.trim().isEmpty()) return "";
        String[] parts = entry.split(" - ", 3);
        if (parts.length < 3) return "";
        String info = parts[2].split("\\n", 2)[0].trim();
        if (directPrefix != null && !directPrefix.isEmpty() && info.startsWith(directPrefix))
            return normalize(info.substring(directPrefix.length()).replaceFirst(":$", ""));
        if (waitingPrefix != null && !waitingPrefix.isEmpty() && info.startsWith(waitingPrefix))
            return normalize(info.substring(waitingPrefix.length()));
        return normalize(parts[1]);
    }
}
