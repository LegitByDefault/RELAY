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
        if (!normalized.matches("[A-Z0-9]{1,9}")) return false;
        prune(nowMillis);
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

    /** Stable preference snapshot; records are sender,message ID,receive time. */
    synchronized String serialize() {
        StringBuilder saved = new StringBuilder();
        for (Map.Entry<String, Long> entry : seen.entrySet()) {
            int separator = entry.getKey().indexOf('\u0000');
            if (separator <= 0) continue;
            if (saved.length() > 0) saved.append('\n');
            saved.append(entry.getKey(), 0, separator).append(',')
                    .append(entry.getKey().substring(separator + 1)).append(',')
                    .append(entry.getValue());
        }
        return saved.toString();
    }

    static RelayReceiveDedupCache restore(String saved) {
        return restore(saved, System.currentTimeMillis());
    }

    static RelayReceiveDedupCache restore(String saved, long nowMillis) {
        RelayReceiveDedupCache cache = new RelayReceiveDedupCache();
        if (saved == null || saved.isEmpty()) return cache;
        for (String line : saved.split("\\r?\\n")) {
            String[] fields = line.split(",", 3);
            if (fields.length != 3) continue;
            try {
                String sender = fields[0].trim().toUpperCase(Locale.US);
                String messageId = fields[1];
                long receivedAt = Long.parseLong(fields[2]);
                // A clock rollback must not erase a recent ID, but retaining
                // a far-future wall-clock value could suppress it for years.
                if (receivedAt > nowMillis) receivedAt = nowMillis;
                long age = nowMillis - receivedAt;
                if (!sender.matches("[A-Z0-9]{1,9}")
                        || !messageId.matches("[A-Z2-7]{20}")
                        || age >= RETENTION_MS
                        || cache.seen.containsKey(sender + "\u0000" + messageId)) continue;
                cache.seen.put(sender + "\u0000" + messageId, receivedAt);
                while (cache.seen.size() > MAX_ENTRIES) {
                    Iterator<String> keys = cache.seen.keySet().iterator();
                    keys.next();
                    keys.remove();
                }
            } catch (RuntimeException malformed) {
                // Ignore malformed preference rows without losing valid entries.
            }
        }
        return cache;
    }

    private void prune(long nowMillis) {
        Iterator<Map.Entry<String, Long>> iterator = seen.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, Long> entry = iterator.next();
            long age = nowMillis - entry.getValue();
            if (age < 0) entry.setValue(nowMillis);
            else if (age >= RETENTION_MS) iterator.remove();
        }
    }

    synchronized int size() {
        return seen.size();
    }
}
