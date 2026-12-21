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
        queue.close();
        assertTrue(queue.isClosed());
        assertFalse(queue.offer(new byte[] {1}));
        assertNull(queue.take());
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
