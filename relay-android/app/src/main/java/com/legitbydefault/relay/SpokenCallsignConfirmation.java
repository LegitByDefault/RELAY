package com.legitbydefault.relay;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Requires repeated, independent finalized speech transcripts before a
 * callsign candidate is promoted to a recognized contact.
 *
 * Feed only final utterance results from the speech engine, never interim
 * hypotheses: interim results are revisions of the same audio and must not
 * count as independent confirmations.
 */
final class SpokenCallsignConfirmation {
    private static final class Observation {
        int matches;
        long lastSeenAt;
        String lastTranscript;
    }

    private final int requiredMatches;
    private final long confirmationWindowMs;
    private final Map<String, Observation> observations = new HashMap<>();
    private final Set<String> alreadyConfirmed = new HashSet<>();

    SpokenCallsignConfirmation(int requiredMatches, long confirmationWindowMs) {
        if (requiredMatches < 2)
            throw new IllegalArgumentException("At least two independent matches are required");
        if (confirmationWindowMs <= 0)
            throw new IllegalArgumentException("Confirmation window must be positive");
        this.requiredMatches = requiredMatches;
        this.confirmationWindowMs = confirmationWindowMs;
    }

    /**
     * Processes one finalized utterance and returns callsigns newly confirmed
     * by this utterance. Identical normalized transcripts cannot increment a
     * candidate twice, protecting against duplicate ASR callbacks.
     */
    synchronized Set<String> observeFinalTranscript(String transcript,
            CallsignRecognizer.Mode mode, long observedAtMs) {
        expire(observedAtMs);
        Set<String> newlyConfirmed = new HashSet<>();
        if (transcript == null || transcript.trim().isEmpty()) return newlyConfirmed;

        String normalizedTranscript = transcript.trim().toUpperCase(Locale.US)
                .replaceAll("\\s+", " ");
        Set<String> candidates = SpokenCallsignParser.extractCandidates(transcript, mode);
        for (String candidate : candidates) {
            if (alreadyConfirmed.contains(candidate)) continue;
            Observation observation = observations.get(candidate);
            if (observation == null) {
                observation = new Observation();
                observations.put(candidate, observation);
            }
            if (normalizedTranscript.equals(observation.lastTranscript)) continue;

            if (observation.matches == 0
                    || observedAtMs - observation.lastSeenAt > confirmationWindowMs
                    || observedAtMs < observation.lastSeenAt) {
                observation.matches = 0;
            }
            observation.matches++;
            observation.lastSeenAt = observedAtMs;
            observation.lastTranscript = normalizedTranscript;

            if (observation.matches >= requiredMatches) {
                newlyConfirmed.add(candidate);
                alreadyConfirmed.add(candidate);
                observations.remove(candidate);
            }
        }
        return newlyConfirmed;
    }

    synchronized void reset() {
        observations.clear();
        alreadyConfirmed.clear();
    }

    private void expire(long nowMs) {
        java.util.Iterator<Map.Entry<String, Observation>> iterator =
                observations.entrySet().iterator();
        while (iterator.hasNext()) {
            Observation observation = iterator.next().getValue();
            if (nowMs < observation.lastSeenAt
                    || nowMs - observation.lastSeenAt > confirmationWindowMs) {
                iterator.remove();
            }
        }
    }
}
