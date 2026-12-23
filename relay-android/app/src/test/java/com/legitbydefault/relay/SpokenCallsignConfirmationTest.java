package com.legitbydefault.relay;

import static org.junit.Assert.*;
import java.util.Set;
import org.junit.Test;

public class SpokenCallsignConfirmationTest {
    @Test public void requiresTwoIndependentFinalUtterances() {
        SpokenCallsignConfirmation confirmation = new SpokenCallsignConfirmation();
        assertTrue(confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 1000L, 10L).isEmpty());
        assertTrue(confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 1200L, 11L).contains("SYKE452"));
    }

    @Test public void ignoresEmptyAndInvalidUtterances() {
        SpokenCallsignConfirmation confirmation = new SpokenCallsignConfirmation();
        assertTrue(confirmation.observeFinalTranscript("",
                CallsignRecognizer.Mode.UNKNOWN, 1000L, 1L).isEmpty());
        assertTrue(confirmation.observeFinalTranscript("ordinary conversation",
                CallsignRecognizer.Mode.UNKNOWN, 1100L, 2L).isEmpty());
    }

    @Test public void duplicateCallbacksFromOneUtteranceDoNotConfirm() {
        SpokenCallsignConfirmation confirmation = new SpokenCallsignConfirmation();
        assertTrue(confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 1000L, 10L).isEmpty());
        assertTrue(confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 1000L, 10L).isEmpty());
        assertTrue(confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 1000L, 10L).isEmpty());
        assertTrue(confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 1200L, 11L).contains("SYKE452"));
    }

    @Test public void acceptsSecondUtteranceAtThirtySecondBoundary() {
        SpokenCallsignConfirmation confirmation = new SpokenCallsignConfirmation();
        assertTrue(confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 1000L, 1L).isEmpty());
        assertTrue(confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 31000L, 2L).contains("SYKE452"));
    }

    @Test public void secondUtteranceAfterWindowStartsANewWindow() {
        SpokenCallsignConfirmation confirmation = new SpokenCallsignConfirmation();
        assertTrue(confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 1000L, 1L).isEmpty());
        assertTrue(confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 31001L, 2L).isEmpty());
        assertTrue(confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 32000L, 3L).contains("SYKE452"));
    }

    @Test public void audioDiscontinuityRequiresTwoFreshUtterances() {
        SpokenCallsignConfirmation confirmation = new SpokenCallsignConfirmation();
        assertTrue(confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 1000L, 1L).isEmpty());
        confirmation.resetPendingObservations();
        assertTrue(confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 1100L, 2L).isEmpty());
        assertTrue(confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 1200L, 3L).contains("SYKE452"));
    }

    @Test public void suppressesLaterMentionsAfterConfirmation() {
        SpokenCallsignConfirmation confirmation = new SpokenCallsignConfirmation();
        assertTrue(confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 1000L, 1L).isEmpty());
        assertTrue(confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 1100L, 2L).contains("SYKE452"));
        assertTrue(confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 1200L, 3L).isEmpty());
    }

    @Test public void boundsRememberedConfirmations() {
        SpokenCallsignConfirmation confirmation = new SpokenCallsignConfirmation();
        for (int i = 0; i < SpokenCallsignConfirmation.MAX_REMEMBERED_CONFIRMATIONS + 1; i++) {
            String call = gmrsCall(i);
            assertTrue(confirmation.observeFinalTranscript(call, CallsignRecognizer.Mode.GMRS,
                    1000L + i * 2L, i * 2L + 1L).isEmpty());
            assertTrue(confirmation.observeFinalTranscript(call, CallsignRecognizer.Mode.GMRS,
                    1001L + i * 2L, i * 2L + 2L).contains(call));
        }

        String oldest = gmrsCall(0);
        assertTrue(confirmation.observeFinalTranscript(oldest, CallsignRecognizer.Mode.GMRS,
                5000L, 50000L).isEmpty());
        assertTrue(confirmation.observeFinalTranscript(oldest, CallsignRecognizer.Mode.GMRS,
                5100L, 50001L).contains(oldest));
    }

    @Test public void resetClearsPendingAndRememberedConfirmations() {
        SpokenCallsignConfirmation confirmation = new SpokenCallsignConfirmation();
        assertTrue(confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 1000L, 1L).isEmpty());
        assertTrue(confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 1100L, 2L).contains("SYKE452"));
        confirmation.reset();
        assertTrue(confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 1200L, 3L).isEmpty());
        assertTrue(confirmation.observeFinalTranscript("SYKE452",
                CallsignRecognizer.Mode.UNKNOWN, 1300L, 4L).contains("SYKE452"));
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
