package com.legitbydefault.relay;

import java.util.ArrayDeque;
import java.util.Arrays;

/**
 * Bounded handoff queue between the real-time AudioRecord callback and a
 * background speech-recognition worker.
 *
 * Audio callbacks must never wait for recognition. When the queue fills, the
 * oldest audio block is discarded and a discontinuity is recorded so the
 * consumer can reset its recognizer before accepting more audio.
 */
final class SpeechAudioQueue {
    private final ArrayDeque<byte[]> blocks = new ArrayDeque<>();
    private final int capacity;
    private boolean closed;
    private boolean discontinuity;
    private long droppedBlocks;
    private long droppedBytes;

    SpeechAudioQueue(int capacity) {
        if (capacity < 1) {
            throw new IllegalArgumentException("capacity must be positive");
        }
        this.capacity = capacity;
    }

    /**
     * Adds a defensive copy without blocking. Returns false when an older
     * block had to be dropped to make room for this block.
     */
    synchronized boolean offer(byte[] pcm) {
        if (pcm == null || pcm.length == 0) {
            return false;
        }
        if (closed) {
            return false;
        }
        boolean retainedAllAudio = true;
        if (blocks.size() == capacity) {
            byte[] discarded = blocks.removeFirst();
            droppedBlocks++;
            droppedBytes += discarded.length;
            discontinuity = true;
            retainedAllAudio = false;
        }
        blocks.addLast(Arrays.copyOf(pcm, pcm.length));
        notifyAll();
        return retainedAllAudio;
    }

    /**
     * Waits for the next block. Returns null after close and queue drain.
     */
    synchronized byte[] take() throws InterruptedException {
        while (blocks.isEmpty() && !closed) {
            wait();
        }
        return blocks.pollFirst();
    }

    /**
     * Reports and clears the audio-gap flag. The worker should reset the
     * recognizer when this returns true, before feeding the next block.
     */
    synchronized boolean consumeDiscontinuity() {
        boolean result = discontinuity;
        discontinuity = false;
        return result;
    }

    synchronized long getDroppedBlocks() {
        return droppedBlocks;
    }

    synchronized long getDroppedBytes() {
        return droppedBytes;
    }

    synchronized int size() {
        return blocks.size();
    }

    synchronized void clear() {
        if (!blocks.isEmpty()) {
            discontinuity = true;
        }
        blocks.clear();
        notifyAll();
    }

    synchronized void close() {
        closed = true;
        blocks.clear();
        notifyAll();
    }

    synchronized boolean isClosed() {
        return closed;
    }
}
