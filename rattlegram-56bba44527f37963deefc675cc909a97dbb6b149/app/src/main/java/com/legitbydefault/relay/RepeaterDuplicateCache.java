package com.legitbydefault.relay;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;

/** Bounded, monotonic-time duplicate suppression for Parrot Mode. */
final class RepeaterDuplicateCache {
    private static final int MAX_ENTRIES = 128;

    private static final class Entry {
        final long receivedAtSeconds;
        final byte[] callsign;
        final byte[] payload;

        Entry(byte[] callsign, byte[] payload, long receivedAtSeconds) {
            this.callsign = Arrays.copyOf(callsign, 10);
            this.payload = Arrays.copyOf(payload, 170);
            this.receivedAtSeconds = receivedAtSeconds;
        }
    }

    private final ArrayList<Entry> entries = new ArrayList<>();

    synchronized boolean shouldForward(byte[] callsign, byte[] payload,
            long nowSeconds, long debounceSeconds) {
        if (debounceSeconds <= 0) {
            entries.clear();
            return true;
        }

        Iterator<Entry> iterator = entries.iterator();
        while (iterator.hasNext()) {
            Entry entry = iterator.next();
            long age = nowSeconds - entry.receivedAtSeconds;
            if (age < 0 || age >= debounceSeconds) {
                iterator.remove();
            } else if (Arrays.equals(entry.callsign, callsign)
                    && Arrays.equals(entry.payload, payload)) {
                return false;
            }
        }

        entries.add(new Entry(callsign, payload, nowSeconds));
        while (entries.size() > MAX_ENTRIES) {
            entries.remove(0);
        }
        return true;
    }

    synchronized int sizeForTesting() {
        return entries.size();
    }
}
