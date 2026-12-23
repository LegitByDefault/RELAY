package com.legitbydefault.relay;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Confirms a spoken callsign only after two independent finalized utterances
 * within the confirmation window. Interim hypotheses and duplicate callbacks
 * from the same utterance can never satisfy the second observation.
 */
final class SpokenCallsignConfirmation {
    static final int MAX_REMEMBERED_CONFIRMATIONS = 512;
    static final long CONFIRMATION_WINDOW_MS = 30_000L;

    private static final class Observation {
        final long observedAtMs;
        final long utteranceId;

        Observation(long observedAtMs, long utteranceId) {
            this.observedAtMs = observedAtMs;
            this.utteranceId = utteranceId;
        }
    }

    private final Map<String, Observation> pending = new LinkedHashMap<>();
    private final Set<String> alreadyConfirmed = new LinkedHashSet<>();

    /**
     * Processes one finalized utterance. A candidate is promoted only when a
     * different finalized utterance repeats it within 30 seconds.
     */
    synchronized Set<String> observeFinalTranscript(String transcript,
            CallsignRecognizer.Mode mode, long observedAtMs, long utteranceId) {
        Set<String> newlyConfirmed = new LinkedHashSet<>();
        expireOldObservations(observedAtMs);
        if (transcript == null || transcript.trim().isEmpty()) return newlyConfirmed;

        Set<String> candidates = SpokenCallsignParser.extractCandidates(transcript, mode);
        for (String candidate : candidates) {
            if (alreadyConfirmed.contains(candidate)) continue;

            Observation previous = pending.get(candidate);
            if (previous == null) {
                pending.put(candidate, new Observation(observedAtMs, utteranceId));
                continue;
            }

            // A repeated callback for one finalized result is not independent
            // evidence. Do not move its original timestamp forward.
            if (previous.utteranceId == utteranceId) continue;

            if (observedAtMs >= previous.observedAtMs
                    && observedAtMs - previous.observedAtMs <= CONFIRMATION_WINDOW_MS) {
                pending.remove(candidate);
                newlyConfirmed.add(candidate);
                alreadyConfirmed.add(candidate);
                while (alreadyConfirmed.size() > MAX_REMEMBERED_CONFIRMATIONS) {
                    Iterator<String> oldest = alreadyConfirmed.iterator();
                    oldest.next();
                    oldest.remove();
                }
            } else {
                // A late or out-of-order utterance becomes the first observation
                // of a new confirmation window.
                pending.put(candidate, new Observation(observedAtMs, utteranceId));
            }
        }
        return newlyConfirmed;
    }

    private void expireOldObservations(long nowMs) {
        Iterator<Map.Entry<String, Observation>> iterator = pending.entrySet().iterator();
        while (iterator.hasNext()) {
            Observation observation = iterator.next().getValue();
            if (nowMs < observation.observedAtMs
                    || nowMs - observation.observedAtMs > CONFIRMATION_WINDOW_MS) {
                iterator.remove();
            }
        }
    }

    /** Dropped audio invalidates unconfirmed observations, not confirmed history. */
    synchronized void resetPendingObservations() {
        pending.clear();
    }

    synchronized void reset() {
        pending.clear();
        alreadyConfirmed.clear();
    }
}
