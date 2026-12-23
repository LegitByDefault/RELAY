package com.legitbydefault.relay;

import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Promotes a callsign candidate after one valid finalized speech utterance.
 *
 * Feed only final utterance results from the speech engine, never interim
 * hypotheses: interim results are revisions of the same audio. Recently
 * confirmed callsigns are remembered to suppress duplicate alerts.
 */
final class SpokenCallsignConfirmation {
    static final int MAX_REMEMBERED_CONFIRMATIONS = 512;

    private final Set<String> alreadyConfirmed = new LinkedHashSet<>();

    /**
     * Processes one finalized utterance. A valid callsign is accepted
     * immediately; repeated callbacks or later mentions do not generate
     * another confirmation while the callsign remains in the bounded cache.
     */
    synchronized Set<String> observeFinalTranscript(String transcript,
            CallsignRecognizer.Mode mode, long observedAtMs, long utteranceId) {
        Set<String> newlyConfirmed = new LinkedHashSet<>();
        if (transcript == null || transcript.trim().isEmpty()) return newlyConfirmed;

        Set<String> candidates = SpokenCallsignParser.extractCandidates(transcript, mode);
        for (String candidate : candidates) {
            if (alreadyConfirmed.contains(candidate)) continue;
            newlyConfirmed.add(candidate);
            alreadyConfirmed.add(candidate);
            while (alreadyConfirmed.size() > MAX_REMEMBERED_CONFIRMATIONS) {
                Iterator<String> oldest = alreadyConfirmed.iterator();
                oldest.next();
                oldest.remove();
            }
        }
        return newlyConfirmed;
    }

    /** Audio gaps do not invalidate callsigns already accepted from a final utterance. */
    synchronized void resetPendingObservations() {
        // No multi-utterance pending state is used.
    }

    synchronized void reset() {
        alreadyConfirmed.clear();
    }
}
