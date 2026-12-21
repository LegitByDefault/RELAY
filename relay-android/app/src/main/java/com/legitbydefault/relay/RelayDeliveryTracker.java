package com.legitbydefault.relay;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * In-memory delivery state for RELAY v1 direct messages.
 * The caller persists conversation text separately and only tracks packets
 * for which an acknowledgement was explicitly requested.
 */
final class RelayDeliveryTracker {
    static final int MAX_ATTEMPTS = 4; // initial transmission plus three retries
    static final long INITIAL_TIMEOUT_MS = 30_000L;
    static final int MAX_PENDING = 128;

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

        Pending(String destination, String messageId, byte[] payload, long now) {
            this.destination = destination;
            this.messageId = messageId;
            this.payload = Arrays.copyOf(payload, payload.length);
            this.nextAttemptAt = now + INITIAL_TIMEOUT_MS;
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
     * Return due retransmissions. Backoff is 30s, 60s, then 120s.
     * Once the fourth transmission has had its final 120s response window,
     * the item expires and is removed without claiming delivery.
     */
    synchronized List<Retry> takeDueRetries(long nowMillis) {
        ArrayList<Retry> due = new ArrayList<>();
        Iterator<Pending> iterator = pending.values().iterator();
        while (iterator.hasNext()) {
            Pending item = iterator.next();
            if (nowMillis < item.nextAttemptAt) continue;
            if (item.attempts >= MAX_ATTEMPTS) {
                iterator.remove();
                continue;
            }
            item.attempts++;
            due.add(new Retry(item.destination, item.messageId, item.payload, item.attempts));
            long wait = Math.min(INITIAL_TIMEOUT_MS << (item.attempts - 1), INITIAL_TIMEOUT_MS * 4L);
            item.nextAttemptAt = nowMillis + wait;
        }
        return due;
    }

    synchronized boolean isPending(String messageId) {
        return pending.containsKey(messageId);
    }

    synchronized int size() {
        return pending.size();
    }
}
