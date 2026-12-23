package com.legitbydefault.relay;

import static org.junit.Assert.*;
import java.util.List;
import org.junit.Test;

public class RelayDeliveryTrackerTest {
    private static final String ID = "ABCDEFGHIJKLMNOPQRST";
    private static final String LOCAL = "K6GWE";
    private static final String PEER = "W1ABC";

    @Test public void firstTransmissionIsTrackedBeforePlaybackAndCommittedAtMarker() {
        RelayDeliveryTracker tracker = new RelayDeliveryTracker();
        tracker.trackBeforeTransmission(PEER, ID, packet(), 0L);
        assertTrue(tracker.isPending(ID));
        assertEquals(1000L, tracker.nextAttemptAt());
        assertTrue(tracker.takeDueRetries(999L).isEmpty());

        // An ACK may arrive before the local playback marker callback.
        RelayPacketCodec.Packet ack = RelayPacketCodec.decode(
                RelayPacketCodec.encodeAcknowledgement(LOCAL, ID));
        assertTrue(tracker.acknowledge(PEER, LOCAL, ack));
        tracker.initialTransmissionCompleted(ID, 1000L);
        assertFalse(tracker.isPending(ID));
    }

    @Test public void uncommittedInitialRecordCanBeRemovedBeforeTransmission() {
        RelayDeliveryTracker tracker = new RelayDeliveryTracker();
        tracker.trackBeforeTransmission(PEER, ID, packet(), 100L);
        assertTrue(tracker.isPending(ID));
        assertTrue(tracker.forget(ID));
        assertFalse(tracker.isPending(ID));
        assertEquals(0, tracker.size());
        assertFalse(tracker.forget(ID));
    }

    @Test public void interruptedInitialTransmissionIsRetriedAfterRestoreWithoutLosingTracking() {
        RelayDeliveryTracker original = new RelayDeliveryTracker();
        original.trackBeforeTransmission(PEER, ID, packet(), 100L);
        String saved = original.serialize();

        RelayDeliveryTracker restored = RelayDeliveryTracker.restore(saved, 500L);
        assertTrue(restored.isPending(ID));
        assertTrue(restored.takeDueRetries(1099L).isEmpty());
        RelayDeliveryTracker.Retry retry = restored.takeDueRetries(1100L).get(0);
        assertEquals(1, retry.attempt);
        restored.retryTransmissionCompleted(ID, 1100L);
        assertEquals(31_100L, restored.nextAttemptAt());
    }

    @Test public void failedInitialTransmissionGetsPromptRetryWithoutCountingAnAttempt() {
        RelayDeliveryTracker tracker = new RelayDeliveryTracker();
        tracker.trackBeforeTransmission(PEER, ID, packet(), 100L);
        tracker.initialTransmissionFailed(ID, 200L);
        assertTrue(tracker.takeDueRetries(1199L).isEmpty());
        RelayDeliveryTracker.Retry retry = tracker.takeDueRetries(1200L).get(0);
        assertEquals(1, retry.attempt);
    }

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

    @Test public void retriesUseBoundedBackoffOnlyAfterPlaybackCompletes() {
        RelayDeliveryTracker tracker = new RelayDeliveryTracker();
        tracker.track(PEER, ID, packet(), 0L);
        assertTrue(tracker.takeDueRetries(29_999L).isEmpty());

        List<RelayDeliveryTracker.Retry> first = tracker.takeDueRetries(30_000L);
        assertEquals(1, first.size());
        assertEquals(2, first.get(0).attempt);
        assertEquals(PEER, first.get(0).destination);
        assertEquals(ID, first.get(0).messageId);
        assertEquals(Long.MAX_VALUE, tracker.nextAttemptAt());
        assertTrue(tracker.takeDueRetries(30_001L).isEmpty());

        tracker.retryTransmissionCompleted(ID, 30_000L);
        assertEquals(90_000L, tracker.nextAttemptAt());
        assertTrue(tracker.takeDueRetries(89_999L).isEmpty());
        List<RelayDeliveryTracker.Retry> second = tracker.takeDueRetries(90_000L);
        assertEquals(1, second.size());
        assertEquals(3, second.get(0).attempt);
        tracker.retryTransmissionCompleted(ID, 90_000L);

        assertEquals(210_000L, tracker.nextAttemptAt());
        assertTrue(tracker.takeDueRetries(209_999L).isEmpty());
        List<RelayDeliveryTracker.Retry> third = tracker.takeDueRetries(210_000L);
        assertEquals(1, third.size());
        assertEquals(4, third.get(0).attempt);
        tracker.retryTransmissionCompleted(ID, 210_000L);
        assertTrue(tracker.isPending(ID));

        assertTrue(tracker.takeDueRetries(329_999L).isEmpty());
        assertTrue(tracker.takeExpired(329_999L).isEmpty());
        List<RelayDeliveryTracker.Expired> expired = tracker.takeExpired(330_000L);
        assertEquals(1, expired.size());
        assertEquals(PEER, expired.get(0).destination);
        assertEquals(ID, expired.get(0).messageId);
        assertFalse(tracker.isPending(ID));
    }

    @Test public void duplicateMessageIdCannotReplaceAnExistingPendingPacket() {
        RelayDeliveryTracker tracker = new RelayDeliveryTracker();
        tracker.track(PEER, ID, packet(), 0L);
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
        tracker.retryTransmissionCompleted(ID, 30_000L);
        assertEquals('R', tracker.takeDueRetries(90_000L).get(0).payload[0]);
    }

    @Test public void pendingDeliveriesSurviveSnapshotRestore() {
        RelayDeliveryTracker original = new RelayDeliveryTracker();
        original.track(PEER, ID, packet(), 10_000L);
        String saved = original.serialize();
        RelayDeliveryTracker restored = RelayDeliveryTracker.restore(saved, 11_000L);
        assertEquals(1, restored.size());
        assertTrue(restored.isPending(ID));
        assertTrue(restored.takeDueRetries(39_999L).isEmpty());
        assertEquals(1, restored.takeDueRetries(40_000L).size());
    }

    @Test public void interruptedRetryClaimSurvivesProcessRestartWithoutConsumingAttempt() {
        RelayDeliveryTracker original = new RelayDeliveryTracker();
        original.track(PEER, ID, packet(), 0L);
        assertEquals(1, original.takeDueRetries(30_000L).size());
        assertEquals(Long.MAX_VALUE, original.nextAttemptAt());

        RelayDeliveryTracker restored = RelayDeliveryTracker.restore(original.serialize(), 31_000L);
        assertEquals(1, restored.size());
        assertTrue(restored.takeDueRetries(31_999L).isEmpty());
        RelayDeliveryTracker.Retry retry = restored.takeDueRetries(32_000L).get(0);
        assertEquals(2, retry.attempt);
        restored.retryTransmissionCompleted(ID, 32_000L);
        assertEquals(92_000L, restored.nextAttemptAt());
    }

    @Test public void restorePreservesReasonableFutureRetryDeadline() {
        RelayDeliveryTracker original = new RelayDeliveryTracker();
        original.track(PEER, ID, packet(), 10_000L);
        RelayDeliveryTracker restored = RelayDeliveryTracker.restore(original.serialize(), 11_000L);
        assertEquals(40_000L, restored.nextAttemptAt());
    }

    @Test public void restoreBoundsFarFutureDeadlineAfterClockRollback() {
        RelayDeliveryTracker original = new RelayDeliveryTracker();
        original.track(PEER, ID, packet(), 10_000L);
        String[] fields = original.serialize().split(",", 6);
        fields[3] = Long.toString(9_000_000_000_000L);
        String saved = String.join(",", fields);
        RelayDeliveryTracker restored = RelayDeliveryTracker.restore(saved, 20_000L);
        assertEquals(50_000L, restored.nextAttemptAt());
    }

    @Test public void restoreMovesStaleDeadlineToShortRetryGrace() {
        RelayDeliveryTracker original = new RelayDeliveryTracker();
        original.track(PEER, ID, packet(), 10_000L);
        String[] fields = original.serialize().split(",", 6);
        fields[3] = "1";
        String saved = String.join(",", fields);
        RelayDeliveryTracker restored = RelayDeliveryTracker.restore(saved, 50_000L);
        assertEquals(51_000L, restored.nextAttemptAt());
    }

    @Test public void restoresLegacyFiveFieldPendingDeliverySnapshots() {
        RelayDeliveryTracker original = new RelayDeliveryTracker();
        original.track(PEER, ID, packet(), 0L);
        String[] fields = original.serialize().split(",", 6);
        String legacy = fields[0] + "," + fields[1] + "," + fields[2] + ","
                + fields[3] + "," + fields[5];
        RelayDeliveryTracker restored = RelayDeliveryTracker.restore(legacy, 1_000L);
        assertTrue(restored.isPending(ID));
        assertEquals(30_000L, restored.nextAttemptAt());
    }

    @Test public void restoreSkipsMalformedRecordsAndRejectsCorruptPacketBytes() {
        RelayDeliveryTracker original = new RelayDeliveryTracker();
        original.track(PEER, ID, packet(), 0L);
        String good = original.serialize();
        String[] fields = good.split(",", 6);
        String hex = fields[5];
        String badAttempts = PEER + "," + ID + ",9,30000,0," + hex;
        String badFlag = PEER + "," + ID + ",1,30000,x," + hex;
        String badPacket = PEER + "," + ID + ",1,30000,0,!" + hex.substring(1);
        RelayDeliveryTracker restored = RelayDeliveryTracker.restore(
                badAttempts + "\n" + badFlag + "\n" + badPacket + "\nnot,a,valid,record", 1_000L);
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
        assertEquals(31_000L, tracker.nextAttemptAt());
        assertTrue(tracker.takeDueRetries(30_999L).isEmpty());
        List<RelayDeliveryTracker.Retry> resumed = tracker.takeDueRetries(31_000L);
        assertEquals(1, resumed.size());
        assertEquals(2, resumed.get(0).attempt);
    }

    @Test public void expiresAfterFinalResponseWindowWithoutCallingItDelivered() {
        RelayDeliveryTracker tracker = new RelayDeliveryTracker();
        tracker.track(PEER, ID, packet(), 0L);
        tracker.takeDueRetries(30_000L);
        tracker.retryTransmissionCompleted(ID, 30_000L);
        tracker.takeDueRetries(90_000L);
        tracker.retryTransmissionCompleted(ID, 90_000L);
        tracker.takeDueRetries(210_000L);
        tracker.retryTransmissionCompleted(ID, 210_000L);
        assertTrue(tracker.takeExpired(329_999L).isEmpty());
        List<RelayDeliveryTracker.Expired> expired = tracker.takeExpired(330_000L);
        assertEquals(1, expired.size());
        assertEquals(PEER, expired.get(0).destination);
        assertEquals(ID, expired.get(0).messageId);
        assertFalse(tracker.isPending(ID));
    }

    @Test public void dueRetryIsVisibleToCwPriorityGateOnlyAtItsDeadline() {
        RelayDeliveryTracker tracker = new RelayDeliveryTracker();
        tracker.track(PEER, ID, packet(), 5_000L);
        assertFalse(tracker.hasDueRetry(34_999L));
        assertTrue(tracker.hasDueRetry(35_000L));
        assertEquals(1, tracker.takeDueRetries(35_000L).size());
        assertFalse(tracker.hasDueRetry(35_001L));
        tracker.retryTransmissionFailed(ID, 35_000L);
        assertFalse(tracker.hasDueRetry(35_999L));
        assertTrue(tracker.hasDueRetry(36_000L));
    }

    @Test public void reportsEarliestPendingDeadline() {
        RelayDeliveryTracker tracker = new RelayDeliveryTracker();
        assertEquals(Long.MAX_VALUE, tracker.nextAttemptAt());
        tracker.track(PEER, ID, packet(), 5_000L);
        assertEquals(35_000L, tracker.nextAttemptAt());
    }

    @Test public void initialDeadlineSaturatesInsteadOfWrappingAtLongMax() {
        RelayDeliveryTracker tracker = new RelayDeliveryTracker();
        tracker.track(PEER, ID, packet(), Long.MAX_VALUE - 10L);
        assertEquals(Long.MAX_VALUE, tracker.nextAttemptAt());
    }

    @Test public void completedRetryDeadlineSaturatesInsteadOfWrappingAtLongMax() {
        RelayDeliveryTracker tracker = new RelayDeliveryTracker();
        tracker.track(PEER, ID, packet(), 0L);
        assertEquals(1, tracker.takeDueRetries(30_000L).size());
        tracker.retryTransmissionCompleted(ID, Long.MAX_VALUE - 10L);
        assertEquals(Long.MAX_VALUE, tracker.nextAttemptAt());
    }

    @Test public void failedRetryGraceDeadlineSaturatesInsteadOfWrappingAtLongMax() {
        RelayDeliveryTracker tracker = new RelayDeliveryTracker();
        tracker.track(PEER, ID, packet(), 0L);
        assertEquals(1, tracker.takeDueRetries(30_000L).size());
        tracker.retryTransmissionFailed(ID, Long.MAX_VALUE - 10L);
        assertEquals(Long.MAX_VALUE, tracker.nextAttemptAt());
    }

    private static byte[] packet() {
        return RelayPacketCodec.encodeData(PEER, ID, true, "TEST");
    }

    private static void assertIllegal(Runnable action) {
        try { action.run(); fail("Expected IllegalArgumentException"); }
        catch (IllegalArgumentException expected) { }
    }
}
