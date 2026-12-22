package com.legitbydefault.relay;

import java.util.Arrays;

/** Idempotency policy for restoring a durable control packet after interruption. */
final class ControlPacketQueuePolicy {
    private ControlPacketQueuePolicy() { }

    static boolean shouldPrepend(byte[] currentHead, byte[] interruptedPacket) {
        return interruptedPacket != null
                && (currentHead == null || !Arrays.equals(currentHead, interruptedPacket));
    }
}
