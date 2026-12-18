package com.legitbydefault.relay;

import java.util.HashMap;
import java.util.Map;

/** Conservative narrow-band CW detector, isolated from the COFDM decoder. */
final class CwDecoder {
    private static final int FRAME_MS = 20;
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
    private int stableToneFrames;
    private final StringBuilder code = new StringBuilder(), output = new StringBuilder();

    synchronized void reset() {
        keyDown = false; pendingState = -1; pendingFrames = 0; markMs = 0; gapMs = 0;
        ditMs = 120; trackedHz = 0; stableToneFrames = 0; code.setLength(0); output.setLength(0);
    }
    synchronized String getText() { return output.toString(); }

    synchronized void process(short[] pcm, int sampleCount, int channelSelect, int sampleRate) {
        int channels = channelSelect == 0 ? 1 : 2;
        int frames = Math.min(sampleCount, pcm.length / channels);
        if (frames < 64 || channelSelect == 4) return;
        double sum = 0;
        for (int i = 0; i < frames; i++) { double v = sample(pcm, i, channelSelect); sum += v * v; }
        double rms = Math.sqrt(sum / frames), bestPower = 0, bestHz = 0;
        if (rms >= 220) {
            for (int hz = 450; hz <= 1050; hz += 25) {
                double coeff = 2.0 * Math.cos(2.0 * Math.PI * hz / sampleRate);
                double q1 = 0, q2 = 0;
                for (int i = 0; i < frames; i++) {
                    double q0 = coeff * q1 - q2 + sample(pcm, i, channelSelect);
                    q2 = q1; q1 = q0;
                }
                double power = q1*q1 + q2*q2 - coeff*q1*q2;
                if (power > bestPower) { bestPower = power; bestHz = hz; }
            }
        }
        double purity = sum > 0 ? 2.0 * bestPower / (frames * sum) : 0;
        boolean tone = rms >= 220 && purity >= 0.72;
        if (tone) {
            if (trackedHz == 0 || Math.abs(bestHz - trackedHz) <= 50) {
                trackedHz = trackedHz == 0 ? bestHz : trackedHz * 0.75 + bestHz * 0.25;
                stableToneFrames++;
            } else { trackedHz = bestHz; stableToneFrames = 1; }
        } else { trackedHz = 0; stableToneFrames = 0; }
        int state = tone && stableToneFrames >= 2 ? 1 : 0;
        if (pendingState == state) pendingFrames++; else { pendingState = state; pendingFrames = 1; }
        if (pendingFrames >= 1 && state != (keyDown ? 1 : 0)) {
            if (state == 1 && !keyDown) {
                if (gapMs >= Math.max(180, ditMs * 2.5)) finishCharacter();
                if (gapMs >= Math.max(420, ditMs * 5.5) && output.length() > 0 && output.charAt(output.length()-1) != ' ') output.append(' ');
                gapMs = 0; keyDown = true; markMs = FRAME_MS;
            } else if (state == 0 && keyDown) {
                keyDown = false;
                if (markMs >= 40 && markMs <= 900) {
                    if (markMs < ditMs * 2) ditMs = clamp((ditMs * 3 + markMs) / 4, 45, 300);
                    else ditMs = clamp((ditMs * 7 + markMs / 3) / 8, 45, 300);
                    code.append(markMs >= ditMs * 2 ? '-' : '.');
                    if (code.length() > 8) code.setLength(0);
                } else code.setLength(0);
                gapMs = 0;
            }
        }
        if (keyDown) markMs += FRAME_MS;
        else {
            gapMs += FRAME_MS;
            if (gapMs >= Math.max(180, ditMs * 2.5)) finishCharacter();
            if (gapMs >= Math.max(420, ditMs * 5.5) && output.length() > 0 && output.charAt(output.length()-1) != ' ') output.append(' ');
        }
        if (output.length() > 240) output.delete(0, output.length()-240);
    }
    private void finishCharacter() {
        if (code.length() == 0) return;
        Character c = MORSE.get(code.toString());
        if (c != null) output.append(c.charValue());
        code.setLength(0);
    }
    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }
    private static double sample(short[] pcm, int frame, int channelSelect) {
        if (channelSelect == 0) return pcm[frame];
        if (channelSelect == 1) return pcm[frame*2];
        if (channelSelect == 2) return pcm[frame*2+1];
        return (pcm[frame*2] + pcm[frame*2+1]) * 0.5;
    }
}