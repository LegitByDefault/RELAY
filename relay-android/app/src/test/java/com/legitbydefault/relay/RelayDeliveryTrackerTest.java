package com.legitbydefault.relay;

import static org.junit.Assert.*;
import java.util.List;
import org.junit.Test;

public class RelayDeliveryTrackerTest {
    private static final String ID = "ABCDEFGHIJKLMNOPQRST";
    private static final String LOCAL = "K6GWE";
    private static final String PEER = "W1ABC";

    @Test public void acceptsOnlyMatchingPeerAckForLocalStation() {
        RelayDeliveryTracker tracker = new RelayDeliveryTracker();
        tracker.track(PEER, ID, packet(), 0L);
        RelayPacketCodec.Packet ack = RelayPacketCodec.decode(
                RelayPacketCodec.encodeAcknowledgement(LOCAL, ID));
        assertFalse(tracker.acknowledge("N0OTHER", LOCAL, ack));
        assertFalse(tracker.acknowledge(PEER, "N0OTHER", ack));
        assertTrue(tracker.isPending(ID));
        assertTrue(tracker.acknowledge(PEER, LOCAL, ack));
        assertFalse(tracker.isPending(ID));
        assertFalse(tracker.acknowledge(PEER, LOCAL, ack));
    }

    @Test public void retriesUseBoundedExponentialBackoff() {
        RelayDeliveryTracker tracker = new RelayDeliveryTracker();
        tracker.track(PEER, ID, packet(), 0L);
        assertTrue(tracker.takeDueRetries(29_999L).isEmpty());

        List<RelayDeliveryTracker.Retry> first = tracker.takeDueRetries(30_000L);
        assertEquals(1, first.size());
        assertEquals(2, first.get(0).attempt);
        assertEquals(PEER, first.get(0).destination);
        assertEquals(ID, first.get(0).messageId);

        assertTrue(tracker.takeDueRetries(89_999L).isEmpty());
        List<RelayDeliveryTracker.Retry> second = tracker.takeDueRetries(90_000L);
        assertEquals(1, second.size());
        assertEquals(3, second.get(0).attempt);

        assertTrue(tracker.takeDueRetries(209_999L).isEmpty());
        List<RelayDeliveryTracker.Retry> third = tracker.takeDueRetries(210_000L);
        assertEquals(1, third.size());
        assertEquals(4, third.get(0).attempt);
        assertTrue(tracker.isPending(ID));

        assertTrue(tracker.takeDueRetries(329_999L).isEmpty());
        assertTrue(tracker.takeDueRetries(330_000L).isEmpty());
        assertFalse(tracker.isPending(ID));
    }

    @Test public void duplicateMessageIdCannotReplaceAnExistingPendingPacket() {
        RelayDeliveryTracker tracker = new RelayDeliveryTracker();
        byte[] first = packet();
        tracker.track(PEER, ID, first, 0L);
        byte[] replacement = RelayPacketCodec.encodeData(PEER, ID, true, "REPLACEMENT");
        assertIllegal(() -> tracker.track(PEER, ID, replacement, 1L));
        RelayDeliveryTracker.Retry retry = tracker.takeDueRetries(30_000L).get(0);
        assertEquals("TEST", RelayPacketCodec.decode(retry.payload).message);
    }

    @Test public void rejectsTruncatedModemPayload() {
        RelayDeliveryTracker tracker = new RelayDeliveryTracker();
        byte[] truncated = java.util.Arrays.copyOf(packet(), 100);
        assertIllegal(() -> tracker.track(PEER, ID, truncated, 0L));
        assertEquals(0, tracker.size());
    }

    @Test public void retryPayloadIsDefensivelyCopied() {
        RelayDeliveryTracker tracker = new RelayDeliveryTracker();
        byte[] original = packet();
        tracker.track(PEER, ID, original, 0L);
        original[0] = 'X';
        RelayDeliveryTracker.Retry retry = tracker.takeDueRetries(30_000L).get(0);
        assertEquals('R', retry.payload[0]);
        retry.payload[0] = 'X';
        assertEquals('R', tracker.takeDueRetries(90_000L).get(0).payload[0]);
    }

    @Test public void pendingDeliveriesSurviveSnapshotRestore() {
        RelayDeliveryTracker original = new RelayDeliveryTracker();
        original.track(PEER, ID, packet(), 10_000L);
        String saved = original.serialize();
        RelayDeliveryTracker restored = RelayDeliveryTracker.restore(saved);
        assertEquals(1, restored.size());
        assertTrue(restored.isPending(ID));
        assertTrue(restored.takeDueRetries(39_999L).isEmpty());
        assertEquals(1, restored.takeDueRetries(40_000L).size());
    }

    @Test public void restoreSkipsMalformedRecordsAndRejectsCorruptPacketBytes() {
        RelayDeliveryTracker original = new RelayDeliveryTracker();
        original.track(PEER, ID, packet(), 0L);
        String good = original.serialize();
        String hex = good.substring(good.lastIndexOf(',') + 1);
        String badAttempts = PEER + "," + ID + ",9,30000," + hex;
        String badPacket = PEER + "," + ID + ",1,30000,!" + hex.substring(1);
        RelayDeliveryTracker restored = RelayDeliveryTracker.restore(
                badAttempts + "\n" + badPacket + "\nnot,a,valid,record");
        assertEquals(0, restored.size());
    }

    @Test public void rejectsPacketsThatDoNotRequestAckOrDoNotMatchIdentity() {
        RelayDeliveryTracker tracker = new RelayDeliveryTracker();
        assertIllegal(() -> tracker.track(PEER, ID,
                RelayPacketCodec.encodeData(PEER, ID, false, "NO ACK"), 0L));
        assertIllegal(() -> tracker.track("N0OTHER", ID, packet(), 0L));
        assertIllegal(() -> tracker.track(PEER, "BAD", packet(), 0L));
        assertEquals(0, tracker.size());
    }

    @Test public void interruptedRetryDoesNotConsumeAnAttempt() {
        RelayDeliveryTracker tracker = new RelayDeliveryTracker();
        tracker.track(PEER, ID, packet(), 0L);
        RelayDeliveryTracker.Retry retry = tracker.takeDueRetries(30_000L).get(0);
        assertEquals(2, retry.attempt);
        tracker.retryTransmissionFailed(ID, 30_000L);
        assertTrue(tracker.takeDueRetries(30_999L).isEmpty());
        List<RelayDeliveryTracker.Retry> resumed = tracker.takeDueRetries(31_000L);
        assertEquals(1, resumed.size());
        assertEquals(2, resumed.get(0).attempt);
    }

    @Test public void expiresAfterFinalResponseWindowWithoutCallingItDelivered() {
        RelayDeliveryTracker tracker = new RelayDeliveryTracker();
        tracker.track(PEER, ID, packet(), 0L);
        tracker.takeDueRetries(30_000L);
        tracker.takeDueRetries(90_000L);
        tracker.takeDueRetries(210_000L);
        assertTrue(tracker.takeExpired(329_999L).isEmpty());
        List<RelayDeliveryTracker.Expired> expired = tracker.takeExpired(330_000L);
        assertEquals(1, expired.size());
        assertEquals(PEER, expired.get(0).destination);
        assertEquals(ID, expired.get(0).messageId);
        assertFalse(tracker.isPending(ID));
    }

    @Test public void reportsEarliestPendingDeadline() {
        RelayDeliveryTracker tracker = new RelayDeliveryTracker();
        assertEquals(Long.MAX_VALUE, tracker.nextAttemptAt());
        tracker.track(PEER, ID, packet(), 5_000L);
        assertEquals(35_000L, tracker.nextAttemptAt());
    }

    private static byte[] packet() {
        return RelayPacketCodec.encodeData(PEER, ID, true, "TEST");
    }

    private static void assertIllegal(Runnable action) {
        try { action.run(); fail("Expected IllegalArgumentException"); }
        catch (IllegalArgumentException expected) { }
    }
}
