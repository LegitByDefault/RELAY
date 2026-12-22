package com.legitbydefault.relay;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.Test;

public class SpokenRecognitionWorkerTest {
    private static final class RecordingEngine implements SpokenRecognitionWorker.Engine {
        final List<String> events = Collections.synchronizedList(new ArrayList<>());
        volatile boolean failOnAccept;

        @Override public boolean acceptWaveform(byte[] pcm16) throws Exception {
            events.add("accept:" + (pcm16[0] & 0xff));
            if (failOnAccept) throw new Exception("synthetic engine failure");
            return true;
        }

        @Override public String getFinalTranscript() {
            events.add("final");
            return "SYKE452";
        }

        @Override public String finish() {
            events.add("finish");
            return "";
        }

        @Override public void reset() {
            events.add("reset");
        }

        @Override public void close() {
            events.add("close");
        }
    }

    private static SpokenRecognitionWorker worker(SpeechAudioQueue queue,
            RecordingEngine engine, AtomicReference<Exception> failure) {
        return new SpokenRecognitionWorker(queue, engine, CallsignRecognizer.Mode.UNKNOWN,
                new SpokenCallsignConfirmation(2, 30_000L), () -> 1_000L,
                new SpokenRecognitionWorker.Listener() {
                    @Override public void onFinalTranscript(String transcript, Set<String> confirmed) { }
                    @Override public void onFailure(Exception error) { failure.set(error); }
                });
    }

    @Test public void stopDrainsQueuedAudioThenFlushesAndClosesEngine() throws Exception {
        SpeechAudioQueue queue = new SpeechAudioQueue(4);
        RecordingEngine engine = new RecordingEngine();
        AtomicReference<Exception> failure = new AtomicReference<>();
        queue.offer(new byte[] {1, 2});
        queue.offer(new byte[] {2, 3});
        SpokenRecognitionWorker worker = worker(queue, engine, failure);

        worker.start();
        worker.stop();

        assertTrue(worker.awaitStopped(2, TimeUnit.SECONDS));
        assertNull(failure.get());
        assertEquals(java.util.Arrays.asList(
                "accept:1", "final", "accept:2", "final", "finish", "close"), engine.events);
    }

    @Test public void discontinuityResetsEngineBeforeNextQueuedAudio() throws Exception {
        SpeechAudioQueue queue = new SpeechAudioQueue(4);
        RecordingEngine engine = new RecordingEngine();
        AtomicReference<Exception> failure = new AtomicReference<>();
        queue.markDiscontinuity();
        queue.offer(new byte[] {7, 8});
        SpokenRecognitionWorker worker = worker(queue, engine, failure);

        worker.start();
        worker.stop();

        assertTrue(worker.awaitStopped(2, TimeUnit.SECONDS));
        assertNull(failure.get());
        assertEquals(java.util.Arrays.asList(
                "reset", "accept:7", "final", "finish", "close"), engine.events);
    }

    @Test public void engineFailureIsReportedAndEngineStillCloses() throws Exception {
        SpeechAudioQueue queue = new SpeechAudioQueue(2);
        RecordingEngine engine = new RecordingEngine();
        engine.failOnAccept = true;
        AtomicReference<Exception> failure = new AtomicReference<>();
        queue.offer(new byte[] {9, 0});
        SpokenRecognitionWorker worker = worker(queue, engine, failure);

        worker.start();

        assertTrue(worker.awaitStopped(2, TimeUnit.SECONDS));
        assertNotNull(failure.get());
        assertEquals("synthetic engine failure", failure.get().getMessage());
        assertEquals(java.util.Arrays.asList("accept:9", "close"), engine.events);
    }
}
