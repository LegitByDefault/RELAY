package com.legitbydefault.relay;

import android.os.SystemClock;

import java.io.File;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Owns one offline speech engine and its bounded audio handoff. Audio producers
 * call offerPcm16() from RELAY's existing recorder callback; recognition and
 * callsign confirmation run on the worker thread.
 */
final class SpokenCallsignRuntime {
    interface Listener {
        void onTranscript(String transcript, Set<String> newlyConfirmed);
        void onFailure(Exception failure);
    }

    private static final int AUDIO_QUEUE_CAPACITY = 50;
    private static final int REQUIRED_MATCHES = 2;
    private static final long CONFIRMATION_WINDOW_MS = 30000L;

    private final SpeechAudioQueue queue;
    private final SpokenRecognitionWorker worker;

    SpokenCallsignRuntime(File modelDirectory, CallsignRecognizer.Mode mode,
            Listener listener) throws Exception {
        if (modelDirectory == null || mode == null || listener == null) {
            throw new IllegalArgumentException("Model directory, callsign mode, and listener are required");
        }
        queue = new SpeechAudioQueue(AUDIO_QUEUE_CAPACITY);
        VoskSpeechEngine engine = new VoskSpeechEngine(modelDirectory.getAbsolutePath());
        worker = new SpokenRecognitionWorker(queue, engine,
                mode,
                new SpokenCallsignConfirmation(REQUIRED_MATCHES, CONFIRMATION_WINDOW_MS),
                SystemClock::elapsedRealtime,
                new SpokenRecognitionWorker.Listener() {
                    @Override public void onFinalTranscript(String transcript,
                            Set<String> newlyConfirmed) {
                        listener.onTranscript(transcript, newlyConfirmed);
                    }
                    @Override public void onFailure(Exception failure) {
                        listener.onFailure(failure);
                    }
                });
        worker.start();
    }

    /**
     * Copies one 16 kHz mono PCM16 block into the bounded queue without waiting
     * for speech recognition. False means older queued audio was dropped.
     */
    boolean offerPcm16(byte[] pcm16) {
        return queue.offer(pcm16);
    }

    /** Forces the recognizer to start a clean segment at the next audio block. */
    void markDiscontinuity() {
        queue.markDiscontinuity();
    }

    /** Stops accepting audio, drains queued samples, and flushes the final result. */
    void stop() {
        worker.stop();
    }

    boolean awaitStopped(long timeout, TimeUnit unit) throws InterruptedException {
        return worker.awaitStopped(timeout, unit);
    }
}
