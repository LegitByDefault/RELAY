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
    static final class AudioBlock {
        final byte[] pcm;
        final boolean discontinuity;

        AudioBlock(byte[] pcm, boolean discontinuity) {
            this.pcm = pcm;
            this.discontinuity = discontinuity;
        }
    }

    /**
     * Atomically associates any pending audio-gap marker with the next block.
     * This avoids a race where a producer drops audio after take() but before
     * a separate consumeDiscontinuity() call.
     */
    synchronized AudioBlock takeBlock() throws InterruptedException {
        while (blocks.isEmpty() && !closed) {
            wait();
        }
        byte[] pcm = blocks.pollFirst();
        if (pcm == null) return null;
        boolean hadDiscontinuity = discontinuity;
        discontinuity = false;
        return new AudioBlock(pcm, hadDiscontinuity);
    }

    synchronized byte[] take() throws InterruptedException {
        AudioBlock block = takeBlock();
        return block == null ? null : block.pcm;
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

    /**
     * Starts a new audio segment. Any queued blocks belong to the old segment
     * and are discarded; the discontinuity marker is attached to the first
     * block offered after this call.
     */
    synchronized void markDiscontinuity() {
        if (!closed) {
            blocks.clear();
            discontinuity = true;
        }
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

    /** Stops accepting input but lets the consumer process queued audio. */
    synchronized void finish() {
        closed = true;
        notifyAll();
    }

    /** Aborts immediately and discards queued audio. */
    synchronized void close() {
        closed = true;
        blocks.clear();
        discontinuity = false;
        notifyAll();
    }

    synchronized boolean isClosed() {
        return closed;
    }
}
