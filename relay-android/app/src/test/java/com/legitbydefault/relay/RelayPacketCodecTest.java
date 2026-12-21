package com.legitbydefault.relay;

import static org.junit.Assert.*;
import java.nio.charset.StandardCharsets;
import org.junit.Test;

public class RelayPacketCodecTest {
    private static final String ID = "0123456789ABCDEFGHJK";

    @Test public void dataRoundTripsUtf8AndAckRequest() {
        byte[] bytes = RelayPacketCodec.encodeData("K6GWE", ID, true, "HELLO – RELAY");
        RelayPacketCodec.Packet p = RelayPacketCodec.decode(bytes);
        assertNotNull(p);
        assertFalse(p.acknowledgement);
        assertEquals("K6GWE", p.destination);
        assertEquals(ID, p.messageId);
        assertTrue(p.acknowledgementRequested);
        assertEquals("HELLO – RELAY", p.message);
    }

    @Test public void acknowledgementRoundTripsWithoutAckRequest() {
        RelayPacketCodec.Packet p = RelayPacketCodec.decode(
                RelayPacketCodec.encodeAcknowledgement("W1ABC", ID));
        assertNotNull(p);
        assertTrue(p.acknowledgement);
        assertFalse(p.acknowledgementRequested);
        assertEquals("W1ABC", p.destination);
        assertEquals(ID, p.messageId);
        assertEquals("", p.message);
    }

    @Test public void maximumMessageFillsAll170Bytes() {
        byte[] bytes = RelayPacketCodec.encodeData("K6GWE", ID, false, repeat('X', 128));
        assertEquals(170, countNonZero(bytes));
        assertEquals(repeat('X', 128), RelayPacketCodec.decode(bytes).message);
        assertEquals(RelayPacketCodec.MODE_170_BYTES, RelayPacketCodec.operationModeForPacket(bytes));
    }

    @Test public void selectsShortAndMediumModes() {
        byte[] ack = RelayPacketCodec.encodeAcknowledgement("W1ABC", ID);
        assertEquals(RelayPacketCodec.MODE_85_BYTES, RelayPacketCodec.operationModeForPacket(ack));
        byte[] medium = RelayPacketCodec.encodeData("K6GWE", ID, false, repeat('M', 50));
        assertEquals(RelayPacketCodec.MODE_128_BYTES, RelayPacketCodec.operationModeForPacket(medium));
    }

    @Test public void rejectsLegacyTextAndCorruptCrc() {
        assertNull(RelayPacketCodec.decode("HELLO".getBytes(StandardCharsets.US_ASCII)));
        byte[] bytes = RelayPacketCodec.encodeData("K6GWE", ID, true, "TEST");
        bytes[40] ^= 1;
        assertNull(RelayPacketCodec.decode(bytes));
    }

    @Test public void rejectsBadFlagsAndMalformedUtf8() {
        byte[] bytes = RelayPacketCodec.encodeData("K6GWE", ID, false, "TEST");
        bytes[5] = '2';
        assertNull(RelayPacketCodec.decode(bytes));
        bytes = RelayPacketCodec.encodeData("K6GWE", ID, false, "TEST");
        bytes[38] = (byte) 0xFF;
        assertNull(RelayPacketCodec.decode(bytes));
    }

    @Test public void rejectsInvalidFieldsAndOversizeMessage() {
        assertIllegal(() -> RelayPacketCodec.encodeData("K6 GWE", ID, false, "TEST"));
        assertIllegal(() -> RelayPacketCodec.encodeData("K6GWE", "BAD", false, "TEST"));
        assertIllegal(() -> RelayPacketCodec.encodeData("K6GWE", ID, false, repeat('X', 129)));
        assertIllegal(() -> RelayPacketCodec.encodeData("K6GWE", ID, false, "A\u0000B"));
    }

    private static void assertIllegal(Runnable action) {
        try { action.run(); fail("Expected IllegalArgumentException"); }
        catch (IllegalArgumentException expected) { }
    }

    private static String repeat(char c, int n) {
        StringBuilder b = new StringBuilder(n);
        for (int i = 0; i < n; i++) b.append(c);
        return b.toString();
    }

    private static int countNonZero(byte[] bytes) {
        int n = 0;
        for (byte b : bytes) if (b != 0) n++;
        return n;
    }
}
