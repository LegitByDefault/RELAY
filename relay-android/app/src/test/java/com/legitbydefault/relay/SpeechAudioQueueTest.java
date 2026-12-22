package com.legitbydefault.relay;

import static org.junit.Assert.*;
import org.junit.Test;

public class SpeechAudioQueueTest {
    @Test public void overflowDropsOldestBlockAndMarksNextBlockDiscontinuous()
            throws Exception {
        SpeechAudioQueue queue = new SpeechAudioQueue(2);
        assertTrue(queue.offer(new byte[] {1, 1}));
        assertTrue(queue.offer(new byte[] {2, 2}));
        assertFalse(queue.offer(new byte[] {3, 3}));
        assertEquals(1L, queue.getDroppedBlocks());
        assertEquals(2L, queue.getDroppedBytes());
        SpeechAudioQueue.AudioBlock first = queue.takeBlock();
        assertArrayEquals(new byte[] {2, 2}, first.pcm);
        assertTrue(first.discontinuity);
        SpeechAudioQueue.AudioBlock second = queue.takeBlock();
        assertArrayEquals(new byte[] {3, 3}, second.pcm);
        assertFalse(second.discontinuity);
    }

    @Test public void explicitGapIsAttachedToNextOfferedBlock() throws Exception {
        SpeechAudioQueue queue = new SpeechAudioQueue(2);
        queue.markDiscontinuity();
        assertTrue(queue.offer(new byte[] {4, 5}));
        SpeechAudioQueue.AudioBlock block = queue.takeBlock();
        assertTrue(block.discontinuity);
        assertArrayEquals(new byte[] {4, 5}, block.pcm);
    }

    @Test public void segmentBoundaryDiscardsOldQueuedAudioAndMarksNewBlock() throws Exception {
        SpeechAudioQueue queue = new SpeechAudioQueue(3);
        assertTrue(queue.offer(new byte[] {1, 1}));
        assertTrue(queue.offer(new byte[] {2, 2}));

        queue.markDiscontinuity();
        assertEquals(0, queue.size());
        assertTrue(queue.offer(new byte[] {3, 3}));

        SpeechAudioQueue.AudioBlock block = queue.takeBlock();
        assertArrayEquals(new byte[] {3, 3}, block.pcm);
        assertTrue(block.discontinuity);
        queue.finish();
        assertNull(queue.takeBlock());
    }

    @Test public void finishDrainsQueuedAudioThenReturnsNull() throws Exception {
        SpeechAudioQueue queue = new SpeechAudioQueue(2);
        queue.offer(new byte[] {7, 8});
        queue.finish();
        assertArrayEquals(new byte[] {7, 8}, queue.takeBlock().pcm);
        assertNull(queue.takeBlock());
        assertFalse(queue.offer(new byte[] {9}));
    }

    @Test public void closeDiscardsQueuedAudioImmediately() throws Exception {
        SpeechAudioQueue queue = new SpeechAudioQueue(2);
        queue.offer(new byte[] {7, 8});
        queue.close();
        assertNull(queue.takeBlock());
        assertFalse(queue.offer(new byte[] {9}));
    }

    @Test public void offeredAudioIsDefensivelyCopied() throws Exception {
        SpeechAudioQueue queue = new SpeechAudioQueue(1);
        byte[] source = new byte[] {1, 2};
        queue.offer(source);
        source[0] = 99;
        assertArrayEquals(new byte[] {1, 2}, queue.takeBlock().pcm);
    }
}
