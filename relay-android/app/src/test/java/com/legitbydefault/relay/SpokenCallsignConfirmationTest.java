package com.legitbydefault.relay;

import static org.junit.Assert.*;
import java.util.Set;
import org.junit.Test;

public class SpokenCallsignConfirmationTest {
    @Test public void acceptsOneValidFinalUtteranceImmediately() {
        SpokenCallsignConfirmation confirmation = new SpokenCallsignConfirmation();
        Set<String> confirmed = confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 1000L, 10L);
        assertTrue(confirmed.contains("SYKE452"));
    }

    @Test public void ignoresEmptyAndInvalidUtterances() {
        SpokenCallsignConfirmation confirmation = new SpokenCallsignConfirmation();
        assertTrue(confirmation.observeFinalTranscript("",
                CallsignRecognizer.Mode.UNKNOWN, 1000L, 1L).isEmpty());
        assertTrue(confirmation.observeFinalTranscript("ordinary conversation",
                CallsignRecognizer.Mode.UNKNOWN, 1100L, 2L).isEmpty());
    }

    @Test public void duplicateCallbacksAndRepeatedMentionsDoNotRepeatConfirmation() {
        SpokenCallsignConfirmation confirmation = new SpokenCallsignConfirmation();
        assertTrue(confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 1000L, 10L).contains("SYKE452"));
        assertTrue(confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 1000L, 10L).isEmpty());
        assertTrue(confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 1200L, 11L).isEmpty());
    }

    @Test public void audioDiscontinuityDoesNotRequireASecondUtterance() {
        SpokenCallsignConfirmation confirmation = new SpokenCallsignConfirmation();
        confirmation.resetPendingObservations();
        assertTrue(confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 1100L, 2L).contains("SYKE452"));
    }

    @Test public void boundsRememberedConfirmations() {
        SpokenCallsignConfirmation confirmation = new SpokenCallsignConfirmation();
        for (int i = 0; i < SpokenCallsignConfirmation.MAX_REMEMBERED_CONFIRMATIONS + 1; i++) {
            String call = gmrsCall(i);
            assertTrue(confirmation.observeFinalTranscript(call, CallsignRecognizer.Mode.GMRS,
                    1000L + i, i + 1L).contains(call));
        }

        // The oldest remembered call falls out of the bounded FIFO history.
        String oldest = gmrsCall(0);
        assertTrue(confirmation.observeFinalTranscript(oldest, CallsignRecognizer.Mode.GMRS,
                2000L, 50000L).contains(oldest));
    }

    @Test public void resetClearsRememberedConfirmations() {
        SpokenCallsignConfirmation confirmation = new SpokenCallsignConfirmation();
        assertTrue(confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 1000L, 1L).contains("SYKE452"));
        confirmation.reset();
        assertTrue(confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 1100L, 2L).contains("SYKE452"));
    }

    private static String gmrsCall(int index) {
        int value = index;
        char fourth = (char) ('A' + value % 26); value /= 26;
        char third = (char) ('A' + value % 26); value /= 26;
        char second = (char) ('A' + value % 26); value /= 26;
        char first = (char) ('Q' + value % 10);
        return new String(new char[] {first, second, third, fourth}) + "452";
    }
}
