package com.legitbydefault.relay;

import org.vosk.Model;
import org.vosk.Recognizer;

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
        return VoskResultParser.extractText(recognizer.getResult());
    }

    @Override
    public synchronized String finish() throws Exception {
        ensureOpen();
        return VoskResultParser.extractText(recognizer.getFinalResult());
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

    private void ensureOpen() {
        if (closed) throw new IllegalStateException("Vosk speech engine is closed");
    }
}
