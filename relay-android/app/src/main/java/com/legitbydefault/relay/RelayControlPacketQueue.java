package com.legitbydefault.relay;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Bounded FIFO for RELAY acknowledgement control frames.
 *
 * Only validated ACK envelopes may enter this queue. It is separate from
 * ordinary text and delivery retries so control traffic can retain priority.
 */
final class RelayControlPacketQueue {
    static final int MAX_PENDING = 32;

    private final ArrayDeque<byte[]> packets = new ArrayDeque<>();
    private final Set<String> queuedIds = new HashSet<>();

    synchronized boolean offerLast(byte[] packet) {
        RelayPacketCodec.Packet decoded = validate(packet);
        if (decoded == null) return false;
        if (queuedIds.contains(key(decoded))) return true;
        if (packets.size() >= MAX_PENDING) return false;
        byte[] copy = Arrays.copyOf(packet, packet.length);
        packets.addLast(copy);
        queuedIds.add(key(decoded));
        return true;
    }

    synchronized boolean offerFirst(byte[] packet) {
        RelayPacketCodec.Packet decoded = validate(packet);
        if (decoded == null) return false;
        if (queuedIds.contains(key(decoded))) return true;
        if (packets.size() >= MAX_PENDING) return false;
        byte[] copy = Arrays.copyOf(packet, packet.length);
        packets.addFirst(copy);
        queuedIds.add(key(decoded));
        return true;
    }

    synchronized byte[] peekFirst() {
        byte[] packet = packets.peekFirst();
        return packet == null ? null : Arrays.copyOf(packet, packet.length);
    }

    synchronized byte[] pollFirst() {
        byte[] packet = packets.pollFirst();
        if (packet != null) {
            RelayPacketCodec.Packet decoded = RelayPacketCodec.decode(packet);
            if (decoded != null) queuedIds.remove(key(decoded));
            return Arrays.copyOf(packet, packet.length);
        }
        return null;
    }

    synchronized boolean isEmpty() {
        return packets.isEmpty();
    }

    synchronized int size() {
        return packets.size();
    }

    /** Stable newline-separated uppercase hex snapshot for SharedPreferences. */
    synchronized String serialize() {
        StringBuilder saved = new StringBuilder();
        for (byte[] packet : packets) {
            if (saved.length() > 0) saved.append('\n');
            saved.append(toHex(packet));
        }
        return saved.toString();
    }

    static RelayControlPacketQueue restore(String saved) {
        RelayControlPacketQueue queue = new RelayControlPacketQueue();
        if (saved == null || saved.isEmpty()) return queue;
        for (String line : saved.split("\\r?\\n")) {
            if (queue.size() >= MAX_PENDING) break;
            try {
                byte[] packet = fromHex(line.trim());
                queue.offerLast(packet);
            } catch (RuntimeException malformed) {
                // Ignore a damaged preference row without losing valid ACKs.
            }
        }
        return queue;
    }

    private static String key(RelayPacketCodec.Packet packet) {
        return packet.destination.length() + ":" + packet.destination + packet.messageId;
    }

    private static RelayPacketCodec.Packet validate(byte[] packet) {
        if (packet == null || packet.length != RelayPacketCodec.MODEM_PAYLOAD_BYTES) return null;
        RelayPacketCodec.Packet decoded = RelayPacketCodec.decode(packet);
        return decoded != null && decoded.acknowledgement ? decoded : null;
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
            throw new IllegalArgumentException("Invalid stored ACK packet");
        byte[] result = new byte[value.length() / 2];
        for (int i = 0; i < result.length; i++)
            result[i] = (byte) Integer.parseInt(value.substring(i * 2, i * 2 + 2), 16);
        return result;
    }
}
