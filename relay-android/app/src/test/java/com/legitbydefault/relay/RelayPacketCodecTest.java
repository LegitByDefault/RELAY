package com.legitbydefault.relay;

import static org.junit.Assert.*;
import java.nio.charset.StandardCharsets;
import org.junit.Test;

public class RelayPacketCodecTest {
    private static final String ID = "ABCDEFGHIJKLMNOPQRST";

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

    @Test public void gpsCoordinateMessageRoundTripsAsAddressedData() {
        String gps = "GPS: 61.21806, -149.90028";
        RelayPacketCodec.Packet p = RelayPacketCodec.decode(
                RelayPacketCodec.encodeData("W1ABC", ID, true, gps));
        assertNotNull(p);
        assertEquals("W1ABC", p.destination);
        assertTrue(p.acknowledgementRequested);
        assertEquals(gps, p.message);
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

    @Test public void selectsModesAtExactCapacityBoundaries() {
        assertEquals(RelayPacketCodec.MODE_85_BYTES,
                RelayPacketCodec.operationModeForPacket(RelayPacketCodec.encodeData("K6GWE", ID, false, repeat('S', 43))));
        assertEquals(RelayPacketCodec.MODE_128_BYTES,
                RelayPacketCodec.operationModeForPacket(RelayPacketCodec.encodeData("K6GWE", ID, false, repeat('M', 44))));
        assertEquals(RelayPacketCodec.MODE_128_BYTES,
                RelayPacketCodec.operationModeForPacket(RelayPacketCodec.encodeData("K6GWE", ID, false, repeat('M', 86))));
        assertEquals(RelayPacketCodec.MODE_170_BYTES,
                RelayPacketCodec.operationModeForPacket(RelayPacketCodec.encodeData("K6GWE", ID, false, repeat('L', 87))));
    }

    @Test public void identifiesMalformedV1WithoutTreatingLegacyTextAsV1() {
        byte[] valid = RelayPacketCodec.encodeData("K6GWE", ID, false, "TEST");
        assertTrue(RelayPacketCodec.hasMagicPrefix(valid));
        valid[5] = 'X';
        assertTrue(RelayPacketCodec.hasMagicPrefix(valid));
        assertNull(RelayPacketCodec.decode(valid));
        assertFalse(RelayPacketCodec.hasMagicPrefix("RLYX ordinary text".getBytes(StandardCharsets.US_ASCII)));
        assertFalse(RelayPacketCodec.hasMagicPrefix("HELLO".getBytes(StandardCharsets.US_ASCII)));
    }

    @Test public void rejectsNonzeroDataAfterZeroPaddingBegins() {
        byte[] bytes = RelayPacketCodec.encodeData("K6GWE", ID, false, "TEST");
        int packetLength = countNonZero(bytes);
        assertTrue(packetLength < bytes.length);
        bytes[packetLength + 3] = 'X';
        assertNull(RelayPacketCodec.decode(bytes));
    }

    @Test public void rejectsLegacyTextAndCorruptCrc() {
        assertNull(RelayPacketCodec.decode("HELLO".getBytes(StandardCharsets.US_ASCII)));
        byte[] bytes = RelayPacketCodec.encodeData("K6GWE", ID, true, "TEST");
        bytes[40] ^= 1;
        assertNull(RelayPacketCodec.decode(bytes));
    }

    @Test public void rejectsBadFlags() {
        byte[] bytes = RelayPacketCodec.encodeData("K6GWE", ID, false, "TEST");
        bytes[5] = '2';
        assertNull(RelayPacketCodec.decode(bytes));
    }

    @Test public void rejectsMalformedUtf8EvenWithValidCrc() {
        byte[] bytes = RelayPacketCodec.encodeData("K6GWE", ID, false, "TEST");
        bytes[38] = (byte) 0xFF;
        int packetLength = countNonZero(bytes);
        int crc = crc16(bytes, 0, packetLength - 4);
        byte[] hex = String.format(java.util.Locale.US, "%04X", crc)
                .getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(hex, 0, bytes, packetLength - 4, 4);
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

    private static int crc16(byte[] bytes, int offset, int length) {
        int crc = 0xFFFF;
        for (int i = offset; i < offset + length; i++) {
            crc ^= (bytes[i] & 0xFF) << 8;
            for (int bit = 0; bit < 8; bit++)
                crc = (crc & 0x8000) != 0 ? ((crc << 1) ^ 0x1021) & 0xFFFF
                        : (crc << 1) & 0xFFFF;
        }
        return crc;
    }
}
