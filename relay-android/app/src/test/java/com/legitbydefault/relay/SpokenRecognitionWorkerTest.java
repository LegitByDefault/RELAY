package com.legitbydefault.relay;

import static org.junit.Assert.*;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.Test;

public class SpokenRecognitionWorkerTest {
    private static final class FakeEngine implements SpokenRecognitionWorker.Engine {
        final ArrayDeque<String> finals = new ArrayDeque<>();
        final List<byte[]> received = new ArrayList<>();
        int resetCount;
        boolean closed;
        String finishTranscript;

        @Override public boolean acceptWaveform(byte[] pcm) {
            received.add(pcm);
            return !finals.isEmpty();
        }
        @Override public String getFinalTranscript() { return finals.removeFirst(); }
        @Override public String finish() { return finishTranscript; }
        @Override public void reset() { resetCount++; }
        @Override public void close() { closed = true; }
    }

    private static final class FixedClock implements SpokenRecognitionWorker.Clock {
        @Override public long elapsedRealtimeMs() { return 1000L; }
    }

    @Test
    public void finalTranscriptsUseIndependentUtteranceIds() throws Exception {
        SpeechAudioQueue queue = new SpeechAudioQueue(4);
        FakeEngine engine = new FakeEngine();
        engine.finals.add("SYKE452");
        engine.finals.add("SYKE452");
        CountDownLatch delivered = new CountDownLatch(2);
        List<Set<String>> confirmations = new ArrayList<>();
        SpokenRecognitionWorker.Listener listener = new SpokenRecognitionWorker.Listener() {
            @Override public synchronized void onFinalTranscript(String transcript,
                    Set<String> newlyConfirmed) {
                confirmations.add(newlyConfirmed);
                delivered.countDown();
            }
            @Override public void onFailure(Exception failure) {
                throw new AssertionError(failure);
            }
        };
        SpokenRecognitionWorker worker = new SpokenRecognitionWorker(queue, engine,
                CallsignRecognizer.Mode.GMRS,
                new SpokenCallsignConfirmation(2, 30000L), new FixedClock(), listener);
        queue.offer(new byte[] {1, 0});
        queue.offer(new byte[] {2, 0});
        worker.start();

        assertTrue("both final transcripts should be delivered",
                delivered.await(2, TimeUnit.SECONDS));
        worker.stop();
        assertTrue(worker.awaitStopped(2, TimeUnit.SECONDS));
        assertTrue(engine.closed);
        synchronized (listener) {
            assertTrue(confirmations.get(0).isEmpty());
            assertTrue(confirmations.get(1).contains("SYKE452"));
        }
    }

    @Test
    public void audioGapResetsRecognizerBeforeNextBlock() throws Exception {
        SpeechAudioQueue queue = new SpeechAudioQueue(1);
        FakeEngine engine = new FakeEngine();
        CountDownLatch delivered = new CountDownLatch(1);
        SpokenRecognitionWorker.Listener listener = new SpokenRecognitionWorker.Listener() {
            @Override public void onFinalTranscript(String transcript, Set<String> confirmed) {
                delivered.countDown();
            }
            @Override public void onFailure(Exception failure) {
                throw new AssertionError(failure);
            }
        };
        // Overflow before the worker starts: block one is discarded and the
        // first block seen by the recognizer must be preceded by reset().
        assertTrue(queue.offer(new byte[] {1}));
        assertFalse(queue.offer(new byte[] {2}));
        engine.finals.add("SYKE452");
        SpokenRecognitionWorker worker = new SpokenRecognitionWorker(queue, engine,
                CallsignRecognizer.Mode.GMRS,
                new SpokenCallsignConfirmation(2, 30000L), new FixedClock(), listener);
        worker.start();

        assertTrue(delivered.await(2, TimeUnit.SECONDS));
        worker.stop();
        assertTrue(worker.awaitStopped(2, TimeUnit.SECONDS));
        assertEquals(1, engine.resetCount);
        assertArrayEquals(new byte[] {2}, engine.received.get(0));
        assertTrue(engine.closed);
    }

    @Test
    public void stopDrainsQueuedAudioAndPublishesRecognizerFinalResult() throws Exception {
        SpeechAudioQueue queue = new SpeechAudioQueue(2);
        FakeEngine engine = new FakeEngine();
        engine.finishTranscript = "SYKE452";
        CountDownLatch delivered = new CountDownLatch(1);
        SpokenRecognitionWorker worker = new SpokenRecognitionWorker(queue, engine,
                CallsignRecognizer.Mode.GMRS,
                new SpokenCallsignConfirmation(2, 30000L), new FixedClock(),
                new SpokenRecognitionWorker.Listener() {
                    @Override public void onFinalTranscript(String transcript, Set<String> confirmed) {
                        assertEquals("SYKE452", transcript);
                        delivered.countDown();
                    }
                    @Override public void onFailure(Exception failure) {
                        throw new AssertionError(failure);
                    }
                });
        queue.offer(new byte[] {7, 0});
        worker.start();
        worker.stop();

        assertTrue(delivered.await(2, TimeUnit.SECONDS));
        assertTrue(worker.awaitStopped(2, TimeUnit.SECONDS));
        assertEquals(1, engine.received.size());
        assertTrue(engine.closed);
    }

    @Test
    public void closingIdleWorkerWakesItAndClosesEngine() throws Exception {
        SpeechAudioQueue queue = new SpeechAudioQueue(1);
        FakeEngine engine = new FakeEngine();
        SpokenRecognitionWorker worker = new SpokenRecognitionWorker(queue, engine,
                CallsignRecognizer.Mode.UNKNOWN,
                new SpokenCallsignConfirmation(2, 30000L), new FixedClock(),
                new SpokenRecognitionWorker.Listener() {
                    @Override public void onFinalTranscript(String transcript, Set<String> confirmed) { }
                    @Override public void onFailure(Exception failure) {
                        throw new AssertionError(failure);
                    }
                });
        worker.start();
        worker.stop();
        assertTrue(worker.awaitStopped(2, TimeUnit.SECONDS));
        assertTrue(engine.closed);
    }
}
