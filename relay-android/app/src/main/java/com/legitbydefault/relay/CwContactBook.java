package com.legitbydefault.relay;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Small persistent-format helper for automatically retained CW station IDs. */
final class CwContactBook {
    private static final int MAX_CONTACTS = 250;
    private final LinkedHashMap<String, Long> contacts = new LinkedHashMap<>();

    CwContactBook(String stored) {
        if (stored == null || stored.isEmpty()) return;
        for (String line : stored.split("\\n")) {
            int separator = line.lastIndexOf('|');
            if (separator <= 0 || separator == line.length() - 1) continue;
            String call = normalize(line.substring(0, separator));
            try {
                long seen = Long.parseLong(line.substring(separator + 1));
                if (isCandidate(call) && seen > 0) contacts.put(call, seen);
            } catch (NumberFormatException ignored) { }
        }
        trim();
    }

    boolean retain(String value, long timestamp) {
        String call = normalize(value);
        if (!isCandidate(call) || timestamp <= 0) return false;
        Long previous = contacts.get(call);
        if (previous != null && timestamp <= previous) return false;
        contacts.remove(call);
        contacts.put(call, timestamp);
        trim();
        return true;
    }

    List<String> getCallsigns() {
        List<String> result = new ArrayList<>(contacts.keySet());
        Collections.reverse(result);
        return result;
    }

    long getLastHeard(String value) {
        Long seen = contacts.get(normalize(value));
        return seen == null ? 0L : seen;
    }

    int size() { return contacts.size(); }

    String serialize() {
        StringBuilder result = new StringBuilder();
        for (Map.Entry<String, Long> entry : contacts.entrySet()) {
            if (result.length() > 0) result.append('\n');
            result.append(entry.getKey()).append('|').append(entry.getValue());
        }
        return result.toString();
    }


    /** Returns only newly appended decoder text, including after its display buffer trims old text. */
    static String newlyAppendedText(String previous, String current) {
        if (current == null || current.isEmpty()) return "";
        if (previous == null || previous.isEmpty()) return current;
        if (current.startsWith(previous)) return current.substring(previous.length());
        int limit = Math.min(previous.length(), current.length());
        for (int overlap = limit; overlap > 0; overlap--) {
            if (previous.regionMatches(previous.length() - overlap, current, 0, overlap))
                return current.substring(overlap);
        }
        return current;
    }

    static boolean isCandidate(String value) {
        if (value == null || value.length() < 3 || value.length() > 9) return false;
        return CallsignRecognizer.recognize(value, CallsignRecognizer.Mode.UNKNOWN).isRecognized();
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.US);
    }

    private void trim() {
        while (contacts.size() > MAX_CONTACTS) {
            String oldest = contacts.keySet().iterator().next();
            contacts.remove(oldest);
        }
    }
}
