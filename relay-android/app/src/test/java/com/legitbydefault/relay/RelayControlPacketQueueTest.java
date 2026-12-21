package com.legitbydefault.relay;

import static org.junit.Assert.*;
import org.junit.Test;

public class RelayControlPacketQueueTest {
    private static final String ID1 = "ABCDEFGHIJKLMNOPQRST";
    private static final String ID2 = "BCDEFGHIJKLMNOPQRSTU";

    private static byte[] ack(String id) {
        return ackTo("K6GWE", id);
    }

    private static byte[] ackTo(String destination, String id) {
        return RelayPacketCodec.encodeAcknowledgement(destination, id);
    }

    @Test public void preservesFifoOrderAndReturnsDefensiveCopies() {
        RelayControlPacketQueue queue = new RelayControlPacketQueue();
        byte[] first = ack(ID1);
        byte[] second = ack(ID2);
        assertTrue(queue.offerLast(first));
        assertTrue(queue.offerLast(second));
        first[0] = 'X';
        byte[] removed = queue.pollFirst();
        assertEquals('R', removed[0]);
        removed[0] = 'X';
        assertEquals(ID2, RelayPacketCodec.decode(queue.pollFirst()).messageId);
        assertTrue(queue.isEmpty());
    }

    @Test public void peekDoesNotRemoveAnUnconfirmedControlFrame() {
        RelayControlPacketQueue queue = new RelayControlPacketQueue();
        queue.offerLast(ack(ID1));
        assertEquals(ID1, RelayPacketCodec.decode(queue.peekFirst()).messageId);
        assertEquals(1, queue.size());
        assertEquals(ID1, RelayPacketCodec.decode(queue.pollFirst()).messageId);
    }

    @Test public void interruptedPacketCanBeRestoredAtFrontWithoutDuplicate() {
        RelayControlPacketQueue queue = new RelayControlPacketQueue();
        assertTrue(queue.offerLast(ack(ID1)));
        assertTrue(queue.offerFirst(ack(ID2)));
        assertTrue(queue.offerFirst(ack(ID2)));
        assertEquals(2, queue.size());
        assertEquals(ID2, RelayPacketCodec.decode(queue.pollFirst()).messageId);
        assertEquals(ID1, RelayPacketCodec.decode(queue.pollFirst()).messageId);
    }

    @Test public void sameMessageIdForDifferentPeersRemainsDistinct() {
        RelayControlPacketQueue queue = new RelayControlPacketQueue();
        assertTrue(queue.offerLast(ackTo("K6GWE", ID1)));
        assertTrue(queue.offerLast(ackTo("W1ABC", ID1)));
        assertEquals("K6GWE", RelayPacketCodec.decode(queue.pollFirst()).destination);
        assertEquals("W1ABC", RelayPacketCodec.decode(queue.pollFirst()).destination);
    }

    @Test public void rejectsNonAckMalformedAndTruncatedFrames() {
        RelayControlPacketQueue queue = new RelayControlPacketQueue();
        assertFalse(queue.offerLast(RelayPacketCodec.encodeData("K6GWE", ID1, false, "TEXT")));
        assertFalse(queue.offerLast(new byte[170]));
        assertFalse(queue.offerLast(new byte[100]));
        assertEquals(0, queue.size());
    }

    @Test public void isBoundedAndDeduplicatesQueuedMessageIds() {
        RelayControlPacketQueue queue = new RelayControlPacketQueue();
        for (int i = 0; i < RelayControlPacketQueue.MAX_PENDING; i++) {
            // Use deterministic valid Base32 IDs.
            char[] chars = new char[20];
            java.util.Arrays.fill(chars, 'A');
            chars[18] = (char) ('A' + (i / 26));
            chars[19] = (char) ('A' + (i % 26));
            assertTrue(queue.offerLast(ack(new String(chars))));
        }
        assertEquals(RelayControlPacketQueue.MAX_PENDING, queue.size());
        assertFalse(queue.offerLast(ack("DDDDDDDDDDDDDDDDDDDD")));
    }

    @Test public void survivesPersistenceAndSkipsMalformedRows() {
        RelayControlPacketQueue original = new RelayControlPacketQueue();
        original.offerLast(ack(ID1));
        original.offerLast(ack(ID2));
        RelayControlPacketQueue restored = RelayControlPacketQueue.restore(
                original.serialize() + "\nnot-hex");
        assertEquals(2, restored.size());
        assertEquals(ID1, RelayPacketCodec.decode(restored.pollFirst()).messageId);
        assertEquals(ID2, RelayPacketCodec.decode(restored.pollFirst()).messageId);
    }
}
