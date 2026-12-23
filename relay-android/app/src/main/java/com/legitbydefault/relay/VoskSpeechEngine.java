package com.legitbydefault.relay;

import org.vosk.Model;
import org.vosk.Recognizer;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Vosk adapter for RELAY's existing audio worker. It accepts PCM bytes supplied
 * by SpeechAudioQueue and never creates or owns an AudioRecord instance.
 */
final class VoskSpeechEngine implements SpokenRecognitionWorker.Engine {
    static final int SAMPLE_RATE_HZ = 16000;

    private final Model model;
    private final Recognizer recognizer;
    private boolean closed;

    VoskSpeechEngine(String modelDirectory) throws Exception {
        if (modelDirectory == null || modelDirectory.trim().isEmpty()) {
            throw new IllegalArgumentException("A Vosk model directory is required");
        }
        model = new Model(modelDirectory);
        Recognizer created = null;
        try {
            created = new Recognizer(model, SAMPLE_RATE_HZ);
        } catch (Exception failure) {
            model.close();
            throw failure;
        }
        recognizer = created;
        recognizer.setWords(true);
    }

    @Override
    public synchronized boolean acceptWaveform(byte[] pcm16) throws Exception {
        ensureOpen();
        if (pcm16 == null || pcm16.length == 0) return false;
        if ((pcm16.length & 1) != 0) {
            throw new IllegalArgumentException("PCM16 input must contain complete samples");
        }
        return recognizer.acceptWaveForm(pcm16, pcm16.length);
    }

    @Override
    public synchronized String getFinalTranscript() throws Exception {
        ensureOpen();
        return transcriptWithUnknowns(recognizer.getResult());
    }

    @Override
    public synchronized String finish() throws Exception {
        ensureOpen();
        return transcriptWithUnknowns(recognizer.getFinalResult());
    }

    @Override
    public synchronized void reset() throws Exception {
        ensureOpen();
        recognizer.reset();
    }

    @Override
    public synchronized void close() {
        if (closed) return;
        closed = true;
        try {
            recognizer.close();
        } finally {
            model.close();
        }
    }

    private static String transcriptWithUnknowns(String json) {
        String fallback = VoskResultParser.extractText(json);
        if (json == null || json.trim().isEmpty()) return fallback;
        try {
            JSONArray words = new JSONObject(json).optJSONArray("result");
            if (words == null || words.length() == 0) return fallback;
            StringBuilder transcript = new StringBuilder();
            for (int i = 0; i < words.length(); i++) {
                JSONObject item = words.optJSONObject(i);
                if (item == null) continue;
                String word = item.optString("word", "").trim();
                if (word.isEmpty()) continue;
                if (item.optDouble("conf", 1.0) < 0.50) word = "[unknown]";
                if (transcript.length() > 0) transcript.append(' ');
                transcript.append(word);
            }
            return transcript.length() == 0 ? fallback : transcript.toString();
        } catch (JSONException malformed) {
            return fallback;
        }
    }

    private void ensureOpen() {
        if (closed) throw new IllegalStateException("Vosk speech engine is closed");
    }
}
