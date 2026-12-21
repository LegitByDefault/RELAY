package com.legitbydefault.relay;

import static org.junit.Assert.*;

import java.util.Set;
import org.junit.Test;

public class SpokenCallsignConfirmationTest {
    private static final CallsignRecognizer.Mode GMRS = CallsignRecognizer.Mode.GMRS;

    @Test public void confirmsOnlyAfterTwoIndependentFinalTranscripts() {
        SpokenCallsignConfirmation confirmation = new SpokenCallsignConfirmation(2, 30000);
        assertTrue(confirmation.observeFinalTranscript("SYKE452", GMRS, 1000).isEmpty());
        Set<String> confirmed = confirmation.observeFinalTranscript(
                "This is Sierra Yankee Kilo Echo four five two", GMRS, 5000);
        assertEquals(1, confirmed.size());
        assertTrue(confirmed.contains("SYKE452"));
    }

    @Test public void duplicateCallbackCannotCountAsSecondObservation() {
        SpokenCallsignConfirmation confirmation = new SpokenCallsignConfirmation(2, 30000);
        assertTrue(confirmation.observeFinalTranscript("SYKE452", GMRS, 1000).isEmpty());
        assertTrue(confirmation.observeFinalTranscript("SYKE452", GMRS, 2000).isEmpty());
        assertTrue(confirmation.observeFinalTranscript("SYKE452", GMRS, 3000).isEmpty());
    }

    @Test public void confirmationExpiresOutsideWindow() {
        SpokenCallsignConfirmation confirmation = new SpokenCallsignConfirmation(2, 10000);
        confirmation.observeFinalTranscript("SYKE452", GMRS, 1000);
        assertTrue(confirmation.observeFinalTranscript("SYKE452 reporting", GMRS, 12000).isEmpty());
        assertEquals(1, confirmation.observeFinalTranscript(
                "Repeating, callsign SYKE452", GMRS, 13000).size());
    }

    @Test public void oneCandidateCannotConfirmAnother() {
        SpokenCallsignConfirmation confirmation = new SpokenCallsignConfirmation(2, 30000);
        confirmation.observeFinalTranscript("SYKE452", GMRS, 1000);
        assertTrue(confirmation.observeFinalTranscript("ABCD123", GMRS, 2000).isEmpty());
        assertEquals(1, confirmation.observeFinalTranscript(
                "SYKE452 again", GMRS, 3000).size());
    }

    @Test public void confirmedCallsignIsReportedOnlyOnceUntilReset() {
        SpokenCallsignConfirmation confirmation = new SpokenCallsignConfirmation(2, 30000);
        confirmation.observeFinalTranscript("SYKE452", GMRS, 1000);
        assertTrue(confirmation.observeFinalTranscript("SYKE452 again", GMRS, 2000)
                .contains("SYKE452"));
        assertTrue(confirmation.observeFinalTranscript("SYKE452", GMRS, 3000).isEmpty());
        confirmation.reset();
        assertTrue(confirmation.observeFinalTranscript("SYKE452", GMRS, 4000).isEmpty());
        assertTrue(confirmation.observeFinalTranscript("SYKE452 again", GMRS, 5000)
                .contains("SYKE452"));
    }

    @Test public void rejectsInvalidConfiguration() {
        try {
            new SpokenCallsignConfirmation(1, 30000);
            fail("single observation must not confirm a callsign");
        } catch (IllegalArgumentException expected) { }
        try {
            new SpokenCallsignConfirmation(2, 0);
            fail("confirmation window must be positive");
        } catch (IllegalArgumentException expected) { }
    }
}
