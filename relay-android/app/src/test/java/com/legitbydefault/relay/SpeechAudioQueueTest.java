package com.legitbydefault.relay;

import static org.junit.Assert.*;

import org.junit.Test;

public class SpeechAudioQueueTest {
    @Test
    public void offerCopiesInputAndTakePreservesOrder() throws Exception {
        SpeechAudioQueue queue = new SpeechAudioQueue(3);
        byte[] first = new byte[] {1, 2, 3};
        assertTrue(queue.offer(first));
        first[0] = 9;
        assertTrue(queue.offer(new byte[] {4, 5}));

        assertArrayEquals(new byte[] {1, 2, 3}, queue.take());
        assertArrayEquals(new byte[] {4, 5}, queue.take());
        assertEquals(0, queue.size());
        assertFalse(queue.consumeDiscontinuity());
    }

    @Test
    public void overflowDropsOldestAndMarksDiscontinuity() throws Exception {
        SpeechAudioQueue queue = new SpeechAudioQueue(2);
        assertTrue(queue.offer(new byte[] {1, 2}));
        assertTrue(queue.offer(new byte[] {3}));
        assertFalse(queue.offer(new byte[] {4, 5, 6}));

        assertEquals(2, queue.size());
        assertEquals(1L, queue.getDroppedBlocks());
        assertEquals(2L, queue.getDroppedBytes());
        assertTrue(queue.consumeDiscontinuity());
        assertFalse(queue.consumeDiscontinuity());
        assertArrayEquals(new byte[] {3}, queue.take());
        assertArrayEquals(new byte[] {4, 5, 6}, queue.take());
    }

    @Test
    public void overflowAfterTakeMarksFollowingBlockNotPreviousBlock() throws Exception {
        SpeechAudioQueue queue = new SpeechAudioQueue(1);
        assertTrue(queue.offer(new byte[] {1}));
        SpeechAudioQueue.AudioBlock first = queue.takeBlock();
        assertArrayEquals(new byte[] {1}, first.pcm);
        assertFalse(first.discontinuity);

        assertTrue(queue.offer(new byte[] {2}));
        assertFalse(queue.offer(new byte[] {3}));
        SpeechAudioQueue.AudioBlock afterGap = queue.takeBlock();
        assertArrayEquals(new byte[] {3}, afterGap.pcm);
        assertTrue(afterGap.discontinuity);
        queue.close();
    }

    @Test
    public void clearMarksGapOnlyWhenAudioWasPending() throws Exception {
        SpeechAudioQueue queue = new SpeechAudioQueue(2);
        queue.clear();
        assertFalse(queue.consumeDiscontinuity());

        queue.offer(new byte[] {7});
        queue.clear();
        assertEquals(0, queue.size());
        assertTrue(queue.consumeDiscontinuity());
        // take() is intentionally blocking while the queue remains open.
        // Close it before asserting the drained-queue sentinel.
        queue.close();
        assertNull(queue.take());
    }

    @Test
    public void closeRejectsNewAudioAndWakesWaitingConsumer() throws Exception {
        SpeechAudioQueue queue = new SpeechAudioQueue(1);
        final byte[][] result = new byte[1][];
        final Throwable[] failure = new Throwable[1];
        final java.util.concurrent.CountDownLatch enteredTake =
                new java.util.concurrent.CountDownLatch(1);
        Thread consumer = new Thread(() -> {
            enteredTake.countDown();
            try {
                result[0] = queue.take();
            } catch (Throwable error) {
                failure[0] = error;
            }
        }, "speech-queue-close-test");
        consumer.setDaemon(true);

        consumer.start();
        assertTrue("consumer did not start", enteredTake.await(1,
                java.util.concurrent.TimeUnit.SECONDS));

        long deadline = System.nanoTime()
                + java.util.concurrent.TimeUnit.SECONDS.toNanos(1);
        while (consumer.getState() != Thread.State.WAITING
                && System.nanoTime() < deadline) {
            Thread.yield();
        }
        boolean wasWaiting = consumer.getState() == Thread.State.WAITING;
        // Always close before asserting, so a failed state check cannot leave
        // a non-daemon test thread blocked in take() and hang the test JVM.
        queue.close();
        consumer.join(1000);

        assertTrue("consumer should be blocked inside take() before close", wasWaiting);
        assertFalse("close() must wake the blocked consumer", consumer.isAlive());
        assertNull(failure[0]);
        assertNull(result[0]);
        assertTrue(queue.isClosed());
        assertFalse(queue.offer(new byte[] {1}));
    }

    @Test
    public void rejectsEmptyInputAndInvalidCapacity() {
        try {
            new SpeechAudioQueue(0);
            fail("zero capacity must be rejected");
        } catch (IllegalArgumentException expected) {
            // expected
        }

        SpeechAudioQueue queue = new SpeechAudioQueue(1);
        assertFalse(queue.offer(null));
        assertFalse(queue.offer(new byte[0]));
        assertEquals(0, queue.size());
    }
}
