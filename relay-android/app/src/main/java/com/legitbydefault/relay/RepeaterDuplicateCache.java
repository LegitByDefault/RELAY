package com.legitbydefault.relay;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;

/** Bounded, monotonic-time duplicate suppression for Parrot Mode. */
final class RepeaterDuplicateCache {
    private static final int MAX_ENTRIES = 128;
    private static final int CALLSIGN_BYTES = 10;
    private static final int PAYLOAD_BYTES = 170;

    private static final class Entry {
        final long receivedAtSeconds;
        final byte[] callsign;
        final byte[] payload;

        Entry(byte[] callsign, byte[] payload, long receivedAtSeconds) {
            this.callsign = callsign;
            this.payload = payload;
            this.receivedAtSeconds = receivedAtSeconds;
        }
    }

    private final ArrayList<Entry> entries = new ArrayList<>();

    synchronized boolean shouldForward(byte[] callsign, byte[] payload,
            long nowSeconds, long debounceSeconds) {
        // The modem contract is a fixed 10-byte callsign and 170-byte
        // payload. Short arrays are accepted for callers that omit zero
        // padding; oversized or null arrays must never be silently truncated
        // into a different packet identity.
        if (callsign == null || payload == null
                || callsign.length > CALLSIGN_BYTES || payload.length > PAYLOAD_BYTES) {
            return false;
        }
        if (debounceSeconds <= 0) {
            entries.clear();
            return true;
        }

        // Normalize both sides to the radio protocol's fixed-width fields.
        // Comparing a 10/170-byte cached value directly with a shorter Java
        // array incorrectly treats omitted trailing zero bytes as a difference.
        byte[] normalizedCallsign = Arrays.copyOf(callsign, CALLSIGN_BYTES);
        byte[] normalizedPayload = Arrays.copyOf(payload, PAYLOAD_BYTES);

        Iterator<Entry> iterator = entries.iterator();
        while (iterator.hasNext()) {
            Entry entry = iterator.next();
            long age = nowSeconds - entry.receivedAtSeconds;
            if (age < 0 || age >= debounceSeconds) {
                iterator.remove();
            } else if (Arrays.equals(entry.callsign, normalizedCallsign)
                    && Arrays.equals(entry.payload, normalizedPayload)) {
                return false;
            }
        }

        entries.add(new Entry(normalizedCallsign, normalizedPayload, nowSeconds));
        while (entries.size() > MAX_ENTRIES) {
            entries.remove(0);
        }
        return true;
    }

    /** Remove a packet that was accepted but never transmitted. */
    synchronized void forget(byte[] callsign, byte[] payload) {
        if (callsign == null || payload == null
                || callsign.length > CALLSIGN_BYTES || payload.length > PAYLOAD_BYTES) return;
        byte[] normalizedCallsign = Arrays.copyOf(callsign, CALLSIGN_BYTES);
        byte[] normalizedPayload = Arrays.copyOf(payload, PAYLOAD_BYTES);
        Iterator<Entry> iterator = entries.iterator();
        while (iterator.hasNext()) {
            Entry entry = iterator.next();
            if (Arrays.equals(entry.callsign, normalizedCallsign)
                    && Arrays.equals(entry.payload, normalizedPayload)) {
                iterator.remove();
                return;
            }
        }
    }

    synchronized int sizeForTesting() {
        return entries.size();
    }
}
