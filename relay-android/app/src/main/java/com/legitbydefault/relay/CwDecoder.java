package com.legitbydefault.relay;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Conservative narrow-band CW detector, isolated from the COFDM decoder. */
final class CwDecoder {
    private static final int FRAME_MS = 10;
    private static final Map<String, Character> MORSE = new HashMap<>();
    static {
        String codes = ".-|-...|-.-.|-..|.|..-.|--.|....|..|.---|-.-|.-..|--|-.|---|.--.|--.-|.-.|...|-|..-|...-|.--|-..-|-.--|--..|-----|.----|..---|...--|....-|.....|-....|--...|---..|----.";
        String chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        String[] parts = codes.split("\\|");
        for (int i = 0; i < chars.length(); i++) MORSE.put(parts[i], chars.charAt(i));
        MORSE.put("-..-.", '/'); MORSE.put(".-.-.", '+'); MORSE.put("..--..", '?');
        MORSE.put(".-.-.-", '.'); MORSE.put("--..--", ','); MORSE.put("-.-.--", '!');
        MORSE.put("-....-", '-'); MORSE.put("-.--.", '('); MORSE.put("-.--.-", ')');
    }
    private boolean keyDown;
    private int pendingState = -1, pendingFrames, markMs, gapMs, ditMs = 120;
    private double trackedHz;
    private int stableToneFrames, toneLossFrames;
    private final StringBuilder code = new StringBuilder(), output = new StringBuilder(), candidate = new StringBuilder();
    private final List<Integer> markDurations = new ArrayList<>(), gapsBeforeMarks = new ArrayList<>();
    private int segmentMarks, validCharacters, invalidCharacters, validMarks, invalidMarks;
    private double markToneHz, toneHzSum, toneHzSquareSum;
    private String lastDebug = "";

    synchronized void reset() {
        resetListeningState();
        output.setLength(0);
    }

    /** Discard a partial character/transmission at pause boundaries but retain decoded history. */
    synchronized void resetListeningState() {
        keyDown = false; pendingState = -1; pendingFrames = 0; markMs = 0; gapMs = 0;
        ditMs = 120; trackedHz = 0; stableToneFrames = 0; toneLossFrames = 0;
        code.setLength(0); candidate.setLength(0);
        markDurations.clear(); gapsBeforeMarks.clear();
        clearSegmentStats();
        lastDebug = "";
    }
    synchronized String getText() { return output.toString(); }
    synchronized String getDebug() { return lastDebug; }

    synchronized void process(short[] pcm, int sampleCount, int channelSelect, int sampleRate) {
        int channels = channelSelect == 0 ? 1 : 2;
        int frames = Math.min(sampleCount, pcm.length / channels);
        if (channelSelect == 4) return;
        int frameSamples = Math.max(64, sampleRate / 100);
        for (int offset = 0; offset + frameSamples <= frames; offset += frameSamples)
            processFrame(pcm, offset, frameSamples, channelSelect, sampleRate);
    }

    private void processFrame(short[] pcm, int offset, int frames, int channelSelect, int sampleRate) {
        double sum = 0;
        for (int i = 0; i < frames; i++) {
            double v = sample(pcm, offset + i, channelSelect);
            sum += v * v;
        }
        double rms = Math.sqrt(sum / frames), bestPower = 0, bestHz = 0;
        if (rms >= 220) {
            for (int hz = 300; hz <= 1200; hz += 25) {
                double coeff = 2.0 * Math.cos(2.0 * Math.PI * hz / sampleRate);
                double q1 = 0, q2 = 0;
                for (int i = 0; i < frames; i++) {
                    double q0 = coeff * q1 - q2 + sample(pcm, offset + i, channelSelect);
                    q2 = q1; q1 = q0;
                }
                double power = q1*q1 + q2*q2 - coeff*q1*q2;
                if (power > bestPower) { bestPower = power; bestHz = hz; }
            }
        }
        double purity = sum > 0 ? 2.0 * bestPower / (frames * sum) : 0;
        boolean tone = rms >= 220 && purity >= 0.72;
        if (tone) {
            toneLossFrames = 0;
            if (trackedHz == 0 || Math.abs(bestHz - trackedHz) <= 50) {
                trackedHz = trackedHz == 0 ? bestHz : trackedHz * 0.75 + bestHz * 0.25;
                stableToneFrames++;
            } else { trackedHz = bestHz; stableToneFrames = 1; }
        } else if (keyDown && toneLossFrames == 0) {
            // Hold the carrier state through one 10 ms dropout caused by fading or static.
            toneLossFrames = 1;
        } else {
            toneLossFrames++;
            trackedHz = 0;
            stableToneFrames = 0;
        }
        int state = (tone && stableToneFrames >= 2) || (keyDown && toneLossFrames == 1) ? 1 : 0;
        if (pendingState == state) pendingFrames++; else { pendingState = state; pendingFrames = 1; }
        if (pendingFrames >= 1 && state != (keyDown ? 1 : 0)) {
            if (state == 1 && !keyDown) {
                gapsBeforeMarks.add(segmentMarks == 0 ? 0 : gapMs);
                gapMs = 0; keyDown = true;
                // Backdate by the first confirming frame so short dits are not lost to debounce.
                markMs = Math.max(0, (stableToneFrames - 1) * FRAME_MS);
                markToneHz = trackedHz;
            } else if (state == 0 && keyDown) {
                keyDown = false;
                segmentMarks++;
                if (markToneHz > 0) { toneHzSum += markToneHz; toneHzSquareSum += markToneHz * markToneHz; }
                markDurations.add(markMs);
                if (markMs >= 40 && markMs <= 900) validMarks++;
                else invalidMarks++;
                gapMs = 0;
            }
        }
        if (keyDown) markMs += FRAME_MS;
        else {
            gapMs += FRAME_MS;
            if (gapMs >= 2000 && segmentMarks > 0) finishTransmission();
        }
        if (output.length() > 240) output.delete(0, output.length()-240);
    }

    private int estimateDitMs() {
        List<Integer> markCandidates = new ArrayList<>();
        for (int duration : markDurations) {
            if (duration < 40 || duration > 900) continue;
            addTimingCandidate(markCandidates, duration);
            addTimingCandidate(markCandidates, duration / 3);
        }
        int estimate = strongestTimingCluster(markCandidates, 120);
        // gapsBeforeMarks[i] is the quiet interval before mark i. Only gaps
        // shorter than a character boundary can contribute one-dit evidence.
        List<Integer> combined = new ArrayList<>(markCandidates);
        int intraCharacterLimit = (int) Math.ceil(estimate * 2.5);
        for (int i = 1; i < gapsBeforeMarks.size(); i++) {
            int correctedGap = gapsBeforeMarks.get(i) - FRAME_MS;
            if (correctedGap >= 40 && correctedGap < intraCharacterLimit)
                addTimingCandidate(combined, correctedGap);
        }
        return clamp(strongestTimingCluster(combined, estimate), 45, 300);
    }

    private static void addTimingCandidate(List<Integer> candidates, int value) {
        if (value >= 30 && value <= 300) candidates.add(value);
    }

    private static int strongestTimingCluster(List<Integer> values, int fallback) {
        if (values.isEmpty()) return fallback;
        int bestCount = 0, bestCenter = fallback;
        for (int seed : values) {
            int tolerance = Math.max(12, seed / 5);
            int count = 0, sum = 0;
            for (int value : values) {
                if (Math.abs(value - seed) <= tolerance) {
                    count++;
                    sum += value;
                }
            }
            int center = Math.round((float) sum / count);
            if (count > bestCount || (count == bestCount && center < bestCenter)) {
                bestCount = count;
                bestCenter = center;
            }
        }
        return bestCount >= 2 ? bestCenter : fallback;
    }

    private void finishCharacter() {
        if (code.length() == 0) return;
        Character c = MORSE.get(code.toString());
        if (c != null) { candidate.append(c.charValue()); validCharacters++; }
        else invalidCharacters++;
        code.setLength(0);
    }
    private void finishTransmission() {
        // Estimate one dit from both mark lengths and intra-character gaps.
        // A dash contributes duration/3 as a timing candidate, so an all-dash
        // identifier (for example O) is not mistaken for an all-dot character.
        ditMs = estimateDitMs();
        code.setLength(0);
        candidate.setLength(0);
        for (int i = 0; i < markDurations.size(); i++) {
            int duration = markDurations.get(i);
            if (duration >= 40 && duration <= 900) {
                code.append(duration >= ditMs * 2 ? '-' : '.');
                if (code.length() > 8) { invalidCharacters++; code.setLength(0); }
            } else {
                if (code.length() > 0) invalidCharacters++;
                code.setLength(0);
            }
            int gapAfter = i + 1 < gapsBeforeMarks.size() ? gapsBeforeMarks.get(i + 1) : 0;
            if (gapAfter >= ditMs * 1.7) finishCharacter();
            if (gapAfter >= ditMs * 4.3 && candidate.length() > 0 && candidate.charAt(candidate.length()-1) != ' ')
                candidate.append(' ');
        }
        finishCharacter();
        double meanHz = segmentMarks > 0 ? toneHzSum / segmentMarks : 0;
        double variance = segmentMarks > 0 ? Math.max(0, toneHzSquareSum / segmentMarks - meanHz * meanHz) : Double.MAX_VALUE;
        double validCharacterRatio = validCharacters + invalidCharacters > 0 ? (double) validCharacters / (validCharacters + invalidCharacters) : 0;
        double validMarkRatio = segmentMarks > 0 ? (double) validMarks / segmentMarks : 0;
        String candidateText = candidate.toString().trim();
        boolean fullIdentifier = segmentMarks >= 5 && validCharacters >= 2;
        boolean shortSiteId = segmentMarks >= 3 && validMarks >= 3
                && validCharacters == 1 && invalidCharacters == 0
                && candidateText.length() == 1;
        boolean enoughEvidence = fullIdentifier || shortSiteId;
        boolean stableCarrier = Math.sqrt(variance) <= 75.0;
        boolean cleanMorse = validCharacterRatio >= 0.60 && validMarkRatio >= 0.65;
        lastDebug = "dit=" + ditMs + " marks=" + markDurations + " gaps=" + gapsBeforeMarks
                + " candidate=" + candidateText + " validChars=" + validCharacters
                + " invalidChars=" + invalidCharacters + " validMarks=" + validMarks
                + " invalidMarks=" + invalidMarks + " carrierStd=" + Math.sqrt(variance);
        if (enoughEvidence && stableCarrier && cleanMorse && candidate.length() > 0) {
            String accepted = candidate.toString().trim();
            if (!accepted.isEmpty()) output.append(accepted).append(' ');
        }
        candidate.setLength(0); code.setLength(0); clearSegmentStats();
    }
    private void clearSegmentStats() {
        segmentMarks = validCharacters = invalidCharacters = validMarks = invalidMarks = 0;
        markDurations.clear(); gapsBeforeMarks.clear();
        toneHzSum = toneHzSquareSum = 0;
    }
    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }
    private static double sample(short[] pcm, int frame, int channelSelect) {
        if (channelSelect == 0) return pcm[frame];
        if (channelSelect == 1) return pcm[frame*2];
        if (channelSelect == 2) return pcm[frame*2+1];
        return (pcm[frame*2] + pcm[frame*2+1]) * 0.5;
    }
}