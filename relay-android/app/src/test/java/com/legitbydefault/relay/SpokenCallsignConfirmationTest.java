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
