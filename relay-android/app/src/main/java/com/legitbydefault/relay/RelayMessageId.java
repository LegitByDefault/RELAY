package com.legitbydefault.relay;

import java.security.SecureRandom;

/** Generates independent 100-bit message identifiers for RELAY v1 packets. */
final class RelayMessageId {
    private static final char[] BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    private RelayMessageId() { }

    static String generate() {
        StringBuilder id = new StringBuilder(20);
        for (int i = 0; i < 20; i++)
            id.append(BASE32[RANDOM.nextInt(BASE32.length)]);
        return id.toString();
    }
}
