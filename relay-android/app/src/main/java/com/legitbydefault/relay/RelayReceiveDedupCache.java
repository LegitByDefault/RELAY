package com.legitbydefault.relay;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Bounded duplicate suppression for received RELAY v1 message IDs. */
final class RelayReceiveDedupCache {
    static final int MAX_ENTRIES = 512;
    static final long RETENTION_MS = 6L * 60L * 60L * 1000L;

    private final LinkedHashMap<String, Long> seen = new LinkedHashMap<>();

    synchronized boolean isDuplicateOrRemember(String sender, String messageId, long nowMillis) {
        if (sender == null || messageId == null || !messageId.matches("[A-Z2-7]{20}"))
            return false;
        String normalized = sender.trim().toUpperCase(Locale.US);
        if (normalized.isEmpty()) return false;
        Iterator<Map.Entry<String, Long>> iterator = seen.entrySet().iterator();
        while (iterator.hasNext()) {
            long age = nowMillis - iterator.next().getValue();
            if (age < 0 || age >= RETENTION_MS) iterator.remove();
        }
        String key = normalized + "\u0000" + messageId;
        if (seen.containsKey(key)) return true;
        seen.put(key, nowMillis);
        while (seen.size() > MAX_ENTRIES) {
            Iterator<String> keys = seen.keySet().iterator();
            if (!keys.hasNext()) break;
            keys.next();
            keys.remove();
        }
        return false;
    }

    synchronized int size() {
        return seen.size();
    }
}
