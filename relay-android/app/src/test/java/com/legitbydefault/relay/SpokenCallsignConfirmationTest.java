package com.legitbydefault.relay;

import static org.junit.Assert.*;
import java.util.Set;
import org.junit.Test;

public class SpokenCallsignConfirmationTest {
    @Test public void requiresTwoIndependentFinalUtterances() {
        SpokenCallsignConfirmation confirmation = new SpokenCallsignConfirmation(2, 30000L);
        assertTrue(confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 1000L, 10L).isEmpty());
        assertTrue(confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 1100L, 10L).isEmpty());
        Set<String> confirmed = confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 1200L, 11L);
        assertTrue(confirmed.contains("SYKE452"));
    }

    @Test public void expiresAnOldObservationOutsideConfirmationWindow() {
        SpokenCallsignConfirmation confirmation = new SpokenCallsignConfirmation(2, 30000L);
        confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 1000L, 1L);
        assertTrue(confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 31001L, 2L).isEmpty());
        assertTrue(confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 31002L, 3L).contains("SYKE452"));
    }

    @Test public void audioDiscontinuityClearsOnlyUnconfirmedObservations() {
        SpokenCallsignConfirmation confirmation = new SpokenCallsignConfirmation(2, 30000L);
        confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 1000L, 1L);
        confirmation.resetPendingObservations();
        assertTrue(confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 1100L, 2L).isEmpty());
        assertTrue(confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 1200L, 3L).contains("SYKE452"));
    }

    @Test public void confirmedCallsignIsNotRepeatedAsNew() {
        SpokenCallsignConfirmation confirmation = new SpokenCallsignConfirmation(2, 30000L);
        confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 1000L, 1L);
        assertTrue(confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 1100L, 2L).contains("SYKE452"));
        assertTrue(confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 1200L, 3L).isEmpty());
    }


    @Test public void boundsIncompleteCandidatesUnderNoisyInput() {
        SpokenCallsignConfirmation confirmation = new SpokenCallsignConfirmation(2, 30000L);
        for (int i = 0; i < SpokenCallsignConfirmation.MAX_PENDING_CANDIDATES + 1; i++) {
            assertTrue(confirmation.observeFinalTranscript(gmrsCall(i),
                    CallsignRecognizer.Mode.GMRS, 1000L, i + 1L).isEmpty());
        }

        // The oldest incomplete candidate was evicted to keep memory bounded.
        assertTrue(confirmation.observeFinalTranscript(gmrsCall(0),
                CallsignRecognizer.Mode.GMRS, 1100L, 10000L).isEmpty());
        assertTrue(confirmation.observeFinalTranscript(gmrsCall(0),
                CallsignRecognizer.Mode.GMRS, 1200L, 10001L).contains(gmrsCall(0)));

        // The newest pending candidate was retained and can still confirm.
        assertTrue(confirmation.observeFinalTranscript(gmrsCall(SpokenCallsignConfirmation.MAX_PENDING_CANDIDATES),
                CallsignRecognizer.Mode.GMRS, 1200L, 10002L).contains(
                        gmrsCall(SpokenCallsignConfirmation.MAX_PENDING_CANDIDATES)));
    }

    @Test public void boundsRememberedConfirmationsAndAllowsOldEntriesToAgeOut() {
        SpokenCallsignConfirmation confirmation = new SpokenCallsignConfirmation(2, 30000L);
        for (int i = 0; i < SpokenCallsignConfirmation.MAX_REMEMBERED_CONFIRMATIONS + 1; i++) {
            String call = gmrsCall(i);
            confirmation.observeFinalTranscript(call, CallsignRecognizer.Mode.GMRS, 1000L, i * 2L + 1L);
            assertTrue(confirmation.observeFinalTranscript(call, CallsignRecognizer.Mode.GMRS,
                    1001L, i * 2L + 2L).contains(call));
        }

        // The oldest remembered call falls out of the bounded FIFO history.
        String oldest = gmrsCall(0);
        assertTrue(confirmation.observeFinalTranscript(oldest, CallsignRecognizer.Mode.GMRS,
                1100L, 50000L).isEmpty());
        assertTrue(confirmation.observeFinalTranscript(oldest, CallsignRecognizer.Mode.GMRS,
                1200L, 50001L).contains(oldest));
    }

    private static String gmrsCall(int index) {
        int value = index;
        char fourth = (char) ('A' + value % 26); value /= 26;
        char third = (char) ('A' + value % 26); value /= 26;
        char second = (char) ('A' + value % 26); value /= 26;
        char first = (char) ('Q' + value % 10);
        return new String(new char[] {first, second, third, fourth}) + "452";
    }

    @Test public void rejectsInvalidConfirmationConfiguration() {
        try {
            new SpokenCallsignConfirmation(1, 30000L);
            fail("One observation must not be sufficient");
        } catch (IllegalArgumentException expected) { }
        try {
            new SpokenCallsignConfirmation(2, 0L);
            fail("Confirmation window must be positive");
        } catch (IllegalArgumentException expected) { }
    }
}
