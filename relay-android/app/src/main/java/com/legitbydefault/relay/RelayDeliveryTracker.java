package com.legitbydefault.relay;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Persistent delivery state for RELAY v1 direct messages.
 * The caller persists conversation text separately and only tracks packets
 * for which an acknowledgement was explicitly requested.
 */
final class RelayDeliveryTracker {
    static final int MAX_ATTEMPTS = 4; // initial transmission plus three retries
    static final long INITIAL_TIMEOUT_MS = 30_000L;
    static final int MAX_PENDING = 128;

    static final class Expired {
        final String destination;
        final String messageId;

        Expired(String destination, String messageId) {
            this.destination = destination;
            this.messageId = messageId;
        }
    }

    static final class Retry {
        final String destination;
        final String messageId;
        final byte[] payload;
        final int attempt;

        Retry(String destination, String messageId, byte[] payload, int attempt) {
            this.destination = destination;
            this.messageId = messageId;
            this.payload = Arrays.copyOf(payload, payload.length);
            this.attempt = attempt;
        }
    }

    private static final class Pending {
        final String destination;
        final String messageId;
        final byte[] payload;
        int attempts = 1;
        long nextAttemptAt;
        boolean retryInFlight;

        Pending(String destination, String messageId, byte[] payload, long now) {
            this.destination = destination;
            this.messageId = messageId;
            this.payload = Arrays.copyOf(payload, payload.length);
            this.nextAttemptAt = addMillisSaturated(now, INITIAL_TIMEOUT_MS);
        }
    }

    private final Map<String, Pending> pending = new LinkedHashMap<>();

    synchronized void track(String destination, String messageId, byte[] payload, long nowMillis) {
        if (destination == null || !destination.matches("[A-Z0-9]{1,9}"))
            throw new IllegalArgumentException("Invalid destination");
        if (messageId == null || !messageId.matches("[A-Z2-7]{20}"))
            throw new IllegalArgumentException("Invalid message ID");
        if (payload == null || payload.length != RelayPacketCodec.MODEM_PAYLOAD_BYTES
                || !RelayPacketCodec.hasMagicPrefix(payload))
            throw new IllegalArgumentException("A fixed 170-byte RELAY v1 packet is required");
        RelayPacketCodec.Packet packet = RelayPacketCodec.decode(payload);
        if (packet == null || packet.acknowledgement || !packet.acknowledgementRequested
                || !destination.equals(packet.destination) || !messageId.equals(packet.messageId))
            throw new IllegalArgumentException("Packet does not match an ACK-requesting direct message");
        if (pending.containsKey(messageId))
            throw new IllegalArgumentException("Message ID is already pending");
        if (pending.size() >= MAX_PENDING)
            throw new IllegalStateException("Too many pending deliveries");
        pending.put(messageId, new Pending(destination, messageId, payload, nowMillis));
    }

    /**
     * Registers an ACK-requesting packet before its first transmission starts.
     * Attempt zero means the initial frame has not yet reached its playback marker.
     */
    synchronized void trackBeforeTransmission(String destination, String messageId,
            byte[] payload, long nowMillis) {
        if (destination == null || !destination.matches("[A-Z0-9]{1,9}"))
            throw new IllegalArgumentException("Invalid destination");
        if (messageId == null || !messageId.matches("[A-Z2-7]{20}"))
            throw new IllegalArgumentException("Invalid message ID");
        if (payload == null || payload.length != RelayPacketCodec.MODEM_PAYLOAD_BYTES
                || !RelayPacketCodec.hasMagicPrefix(payload))
            throw new IllegalArgumentException("A fixed 170-byte RELAY v1 packet is required");
        RelayPacketCodec.Packet packet = RelayPacketCodec.decode(payload);
        if (packet == null || packet.acknowledgement || !packet.acknowledgementRequested
                || !destination.equals(packet.destination) || !messageId.equals(packet.messageId))
            throw new IllegalArgumentException("Packet does not match an ACK-requesting direct message");
        if (pending.containsKey(messageId))
            throw new IllegalArgumentException("Message ID is already pending");
        if (pending.size() >= MAX_PENDING)
            throw new IllegalStateException("Too many pending deliveries");
        Pending item = new Pending(destination, messageId, payload, nowMillis);
        item.attempts = 0;
        item.nextAttemptAt = addMillisSaturated(nowMillis, 1000L);
        pending.put(messageId, item);
    }

    /** Commit the initial transmission only after its complete playback marker. */
    synchronized void initialTransmissionCompleted(String messageId, long nowMillis) {
        Pending item = pending.get(messageId);
        if (item == null || item.attempts != 0) return;
        item.attempts = 1;
        item.nextAttemptAt = addMillisSaturated(nowMillis, INITIAL_TIMEOUT_MS);
    }

    /** Make an interrupted initial transmission eligible for a prompt full retry. */
    synchronized void initialTransmissionFailed(String messageId, long nowMillis) {
        Pending item = pending.get(messageId);
        if (item == null || item.attempts != 0) return;
        item.nextAttemptAt = addMillisSaturated(nowMillis, 1000L);
    }

    /** Accept only an ACK from the addressed peer, for this station, with the exact message ID. */
    synchronized boolean acknowledge(String sender, String localCallsign, RelayPacketCodec.Packet packet) {
        if (sender == null || localCallsign == null || packet == null || !packet.acknowledgement)
            return false;
        String peer = sender.trim().toUpperCase(Locale.US);
        String local = localCallsign.trim().toUpperCase(Locale.US);
        if (!local.equals(packet.destination)) return false;
        Pending item = pending.get(packet.messageId);
        if (item == null || !item.destination.equals(peer)) return false;
        pending.remove(packet.messageId);
        return true;
    }

    /**
     * Claim due retries without counting them as transmitted. A retry becomes
     * an attempt only after its complete AudioTrack playback marker is reached.
     */
    synchronized List<Retry> takeDueRetries(long nowMillis) {
        ArrayList<Retry> due = new ArrayList<>();
        for (Pending item : pending.values()) {
            if (item.retryInFlight || nowMillis < item.nextAttemptAt
                    || item.attempts >= MAX_ATTEMPTS) continue;
            item.retryInFlight = true;
            due.add(new Retry(item.destination, item.messageId, item.payload, item.attempts + 1));
        }
        return due;
    }

    /** Commit a retry only after the complete modem audio frame has played. */
    synchronized void retryTransmissionCompleted(String messageId, long nowMillis) {
        Pending item = pending.get(messageId);
        if (item == null || !item.retryInFlight) return;
        item.retryInFlight = false;
        item.attempts = Math.min(MAX_ATTEMPTS, item.attempts + 1);
        long wait = Math.min(INITIAL_TIMEOUT_MS << (item.attempts - 1), INITIAL_TIMEOUT_MS * 4L);
        item.nextAttemptAt = addMillisSaturated(nowMillis, wait);
    }

    /** Restore an interrupted retry promptly without consuming an attempt. */
    synchronized void retryTransmissionFailed(String messageId, long nowMillis) {
        Pending item = pending.get(messageId);
        if (item == null || !item.retryInFlight) return;
        item.retryInFlight = false;
        item.nextAttemptAt = addMillisSaturated(nowMillis, 1000L);
    }

    /** Remove entries whose final response window has elapsed, without claiming delivery. */
    synchronized List<Expired> takeExpired(long nowMillis) {
        ArrayList<Expired> expired = new ArrayList<>();
        Iterator<Map.Entry<String, Pending>> iterator = pending.entrySet().iterator();
        while (iterator.hasNext()) {
            Pending item = iterator.next().getValue();
            if (!item.retryInFlight && item.attempts >= MAX_ATTEMPTS
                    && nowMillis >= item.nextAttemptAt) {
                expired.add(new Expired(item.destination, item.messageId));
                iterator.remove();
            }
        }
        return expired;
    }

    /** Stable text snapshot for SharedPreferences; packet bytes are stored as hex. */
    synchronized String serialize() {
        StringBuilder saved = new StringBuilder();
        for (Pending item : pending.values()) {
            if (saved.length() > 0) saved.append('\n');
            saved.append(item.destination).append(',')
                    .append(item.messageId).append(',')
                    .append(item.attempts).append(',')
                    .append(item.nextAttemptAt).append(',')
                    .append(item.retryInFlight ? '1' : '0').append(',')
                    .append(toHex(item.payload));
        }
        return saved.toString();
    }

    /** Restore only fully validated records; interrupted retries become due promptly. */
    static RelayDeliveryTracker restore(String saved) {
        return restore(saved, System.currentTimeMillis());
    }

    static RelayDeliveryTracker restore(String saved, long nowMillis) {
        RelayDeliveryTracker tracker = new RelayDeliveryTracker();
        if (saved == null || saved.isEmpty()) return tracker;
        for (String line : saved.split("\\r?\\n")) {
            String[] fields = line.split(",", 6);
            if ((fields.length != 5 && fields.length != 6)
                    || tracker.pending.size() >= MAX_PENDING) continue;
            try {
                String destination = fields[0];
                String id = fields[1];
                int attempts = Integer.parseInt(fields[2]);
                long nextAttemptAt = Long.parseLong(fields[3]);
                if (fields.length == 6 && !("0".equals(fields[4]) || "1".equals(fields[4])))
                    continue;
                boolean retryInFlight = fields.length == 6 && "1".equals(fields[4]);
                byte[] payload = fromHex(fields[fields.length - 1]);
                if (!destination.matches("[A-Z0-9]{1,9}") || !id.matches("[A-Z2-7]{20}")
                        || attempts < 0 || attempts > MAX_ATTEMPTS
                        || payload.length != RelayPacketCodec.MODEM_PAYLOAD_BYTES) continue;
                RelayPacketCodec.Packet packet = RelayPacketCodec.decode(payload);
                if (packet == null || packet.acknowledgement || !packet.acknowledgementRequested
                        || !destination.equals(packet.destination) || !id.equals(packet.messageId)
                        || tracker.pending.containsKey(id)) continue;
                Pending item = new Pending(destination, id, payload, 0L);
                item.attempts = attempts;
                item.retryInFlight = false;
                // A process may have died after a retry was claimed but before
                // its playback marker. Re-send it promptly rather than silently
                // consuming an attempt or waiting through a false backoff window.
                // Wall-clock changes can also make persisted deadlines stale or
                // implausibly distant; constrain restored waits to this protocol's
                // maximum backoff rather than trusting an arbitrary timestamp.
                item.nextAttemptAt = retryInFlight
                        ? addMillisSaturated(nowMillis, 1000L)
                        : normalizeRestoredDeadline(nextAttemptAt, nowMillis, attempts);
                tracker.pending.put(id, item);
            } catch (RuntimeException malformed) {
                // Ignore one bad preference record without losing valid records.
            }
        }
        return tracker;
    }

    static long normalizeRestoredDeadline(long savedDeadline, long nowMillis, int attempts) {
        long earliest = addMillisSaturated(nowMillis, 1000L);
        if (attempts == 0) {
            // The initial frame had not reached its playback marker when the
            // process stopped. Resume it promptly rather than waiting 30 sec.
            return savedDeadline < nowMillis ? earliest : Math.min(savedDeadline, earliest);
        }
        long expectedWait = Math.min(INITIAL_TIMEOUT_MS << (attempts - 1),
                INITIAL_TIMEOUT_MS * 4L);
        long latest = addMillisSaturated(nowMillis, expectedWait);
        if (savedDeadline < nowMillis) return earliest;
        return Math.min(savedDeadline, latest);
    }

    private static long addMillisSaturated(long value, long delta) {
        if (delta > 0L && value > Long.MAX_VALUE - delta) return Long.MAX_VALUE;
        return value + delta;
    }

    private static String toHex(byte[] bytes) {
        final char[] digits = "0123456789ABCDEF".toCharArray();
        char[] result = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int value = bytes[i] & 0xFF;
            result[i * 2] = digits[value >>> 4];
            result[i * 2 + 1] = digits[value & 0x0F];
        }
        return new String(result);
    }

    private static byte[] fromHex(String value) {
        if (value == null || value.length() != RelayPacketCodec.MODEM_PAYLOAD_BYTES * 2
                || !value.matches("[0-9A-Fa-f]+"))
            throw new IllegalArgumentException("Invalid stored packet");
        byte[] result = new byte[value.length() / 2];
        for (int i = 0; i < result.length; i++)
            result[i] = (byte) Integer.parseInt(value.substring(i * 2, i * 2 + 2), 16);
        return result;
    }

    /** Remove a just-registered record when its required durable commit fails. */
    synchronized boolean forget(String messageId) {
        return pending.remove(messageId) != null;
    }

    synchronized boolean isPending(String messageId) {
        return pending.containsKey(messageId);
    }

    /** True when an unclaimed retry deadline has arrived and should precede CW ID. */
    synchronized boolean hasDueRetry(long nowMillis) {
        for (Pending item : pending.values()) {
            if (!item.retryInFlight && item.attempts < MAX_ATTEMPTS
                    && nowMillis >= item.nextAttemptAt) return true;
        }
        return false;
    }

    synchronized long nextAttemptAt() {
        long next = Long.MAX_VALUE;
        for (Pending item : pending.values())
            if (!item.retryInFlight) next = Math.min(next, item.nextAttemptAt);
        return next;
    }

    synchronized int size() {
        return pending.size();
    }
}
