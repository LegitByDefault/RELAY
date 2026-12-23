package com.legitbydefault.relay;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Consumes queued mono PCM on a dedicated thread and promotes valid callsign candidates from each finalized speech utterance. The engine is deliberately
 * injected: the worker never opens a microphone or depends on a particular
 * speech-recognition vendor.
 */
final class SpokenRecognitionWorker implements Runnable {
    interface Engine {
        /** Feed one PCM16 little-endian block; true means a final result is ready. */
        boolean acceptWaveform(byte[] pcm16) throws Exception;
        /** Return the final transcript corresponding to the last accepted block. */
        String getFinalTranscript() throws Exception;
        /** Flush and return any final transcript remaining when input ends. */
        String finish() throws Exception;
        /** Discard partial decoder state after an audio gap. */
        void reset() throws Exception;
        void close() throws Exception;
    }

    interface Clock {
        long elapsedRealtimeMs();
    }

    interface Listener {
        /** Called on the worker thread. The confirmed set is immutable. */
        void onFinalTranscript(String transcript, Set<String> newlyConfirmed);
        void onFailure(Exception failure);
    }

    private final SpeechAudioQueue queue;
    private final Engine engine;
    private final CallsignRecognizer.Mode mode;
    private final SpokenCallsignConfirmation confirmation;
    private final Clock clock;
    private final Listener listener;
    private final CountDownLatch stopped = new CountDownLatch(1);
    private Thread thread;
    private boolean started;
    private long nextUtteranceId = 1L;

    SpokenRecognitionWorker(SpeechAudioQueue queue, Engine engine,
            CallsignRecognizer.Mode mode, SpokenCallsignConfirmation confirmation,
            Clock clock, Listener listener) {
        if (queue == null || engine == null || mode == null || confirmation == null
                || clock == null || listener == null) {
            throw new IllegalArgumentException("Worker dependencies are required");
        }
        this.queue = queue;
        this.engine = engine;
        this.mode = mode;
        this.confirmation = confirmation;
        this.clock = clock;
        this.listener = listener;
    }

    /** Starts the worker once. The returned thread is useful for lifecycle tests. */
    synchronized Thread start() {
        if (started) throw new IllegalStateException("Worker already started");
        started = true;
        thread = new Thread(this, "RELAY-spoken-recognition");
        thread.setDaemon(true);
        thread.start();
        return thread;
    }

    /** Stops capture input and drains already-queued audio before engine shutdown. */
    void stop() {
        queue.finish();
    }

    boolean awaitStopped(long timeout, TimeUnit unit) throws InterruptedException {
        return stopped.await(timeout, unit);
    }

    private void publishFinalTranscript(String transcript) {
        if (transcript == null || transcript.trim().isEmpty()) return;
        if (nextUtteranceId == Long.MAX_VALUE) {
            throw new IllegalStateException("Speech utterance ID space exhausted");
        }
        Set<String> confirmed = confirmation.observeFinalTranscript(
                transcript, mode, clock.elapsedRealtimeMs(), nextUtteranceId++);
        listener.onFinalTranscript(transcript,
                Collections.unmodifiableSet(new HashSet<>(confirmed)));
    }

    @Override
    public void run() {
        try {
            while (!Thread.currentThread().isInterrupted()) {
                SpeechAudioQueue.AudioBlock block = queue.takeBlock();
                if (block == null) break;

                // The gap marker is captured atomically with this block, so
                // a later producer-side overflow cannot reset state too early.
                // Never stitch words across dropped audio.
                if (block.discontinuity) {
                    engine.reset();
                    confirmation.resetPendingObservations();
                }

                if (engine.acceptWaveform(block.pcm)) {
                    publishFinalTranscript(engine.getFinalTranscript());
                }
            }
            if (!Thread.currentThread().isInterrupted()) {
                publishFinalTranscript(engine.finish());
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (Exception failure) {
            try {
                listener.onFailure(failure);
            } catch (RuntimeException ignored) {
                // A UI/listener failure must not prevent engine cleanup.
            }
        } finally {
            queue.close();
            try {
                engine.close();
            } catch (Exception closeFailure) {
                try {
                    listener.onFailure(closeFailure);
                } catch (RuntimeException ignored) { }
            }
            stopped.countDown();
        }
    }
}
