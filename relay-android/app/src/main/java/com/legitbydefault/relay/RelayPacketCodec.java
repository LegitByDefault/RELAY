package com.legitbydefault.relay;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;

/** RELAY v1 envelope codec. Packet routing is deliberately kept separate from legacy text. */
final class RelayPacketCodec {
    static final int MODE_85_BYTES = 17;
    static final int MODE_128_BYTES = 18;
    static final int MODE_170_BYTES = 19;
    static final int MODEM_PAYLOAD_BYTES = 170;
    static final int MAX_MESSAGE_BYTES = 128;

    private static final byte[] MAGIC = {'R', 'L', 'Y', '1'};
    private static final int HEADER_BYTES = 38;
    private static final int CRC_BYTES = 4;

    static final class Packet {
        final boolean acknowledgement;
        final String destination;
        final String messageId;
        final boolean acknowledgementRequested;
        final String message;

        Packet(boolean ack, String destination, String messageId, boolean requestAck, String message) {
            this.acknowledgement = ack;
            this.destination = destination;
            this.messageId = messageId;
            this.acknowledgementRequested = requestAck;
            this.message = message;
        }
    }

    private RelayPacketCodec() { }

    static byte[] encodeData(String destination, String messageId, boolean requestAck, String message) {
        if (message == null) throw new IllegalArgumentException("Message is required");
        byte[] body = message.getBytes(StandardCharsets.UTF_8);
        if (body.length > MAX_MESSAGE_BYTES || containsZero(body))
            throw new IllegalArgumentException("Message must be at most 128 UTF-8 bytes and contain no NUL");
        return encode('D', requestAck, destination, messageId, body);
    }

    static byte[] encodeAcknowledgement(String destination, String messageId) {
        return encode('A', false, destination, messageId, new byte[0]);
    }

    private static byte[] encode(char type, boolean requestAck, String destination,
            String messageId, byte[] body) {
        if (!validDestination(destination)) throw new IllegalArgumentException("Invalid destination callsign");
        if (!validId(messageId)) throw new IllegalArgumentException("Message ID must be 20 Base32 characters");
        byte[] result = new byte[MODEM_PAYLOAD_BYTES];
        int packetLength = HEADER_BYTES + body.length + CRC_BYTES;
        ByteBuffer out = ByteBuffer.wrap(result);
        out.put(MAGIC);
        out.put((byte) type);
        out.put((byte) (requestAck ? '1' : '0'));
        byte[] dest = destination.getBytes(StandardCharsets.US_ASCII);
        out.put(dest);
        for (int i = dest.length; i < 9; i++) out.put((byte) ' ');
        out.put(messageId.getBytes(StandardCharsets.US_ASCII));
        out.put(String.format(java.util.Locale.US, "%03d", body.length).getBytes(StandardCharsets.US_ASCII));
        out.put(body);
        int crc = crc16(result, 0, packetLength - CRC_BYTES);
        out.put(String.format(java.util.Locale.US, "%04X", crc).getBytes(StandardCharsets.US_ASCII));
        return result;
    }

    /** Identifies a v1 frame even when its remaining contents are malformed. */
    static boolean hasMagicPrefix(byte[] modemPayload) {
        return modemPayload != null && modemPayload.length >= MAGIC.length && hasMagic(modemPayload);
    }

    /** Returns null for legacy text, malformed envelopes, bad CRCs, or invalid UTF-8. */
    static Packet decode(byte[] modemPayload) {
        if (modemPayload == null || modemPayload.length < HEADER_BYTES + CRC_BYTES) return null;
        int packetLength = 0;
        while (packetLength < modemPayload.length && modemPayload[packetLength] != 0) packetLength++;
        if (packetLength < HEADER_BYTES + CRC_BYTES || !hasMagic(modemPayload)) return null;
        // The modem payload is zero-padded; reject hidden bytes after the frame terminator.
        for (int i = packetLength; i < modemPayload.length; i++) {
            if (modemPayload[i] != 0) return null;
        }
        char type = (char) modemPayload[4];
        char flags = (char) modemPayload[5];
        if ((type != 'D' && type != 'A') || (flags != '0' && flags != '1')) return null;
        if (type == 'A' && flags != '0') return null;

        String destination = ascii(modemPayload, 6, 9).trim();
        String id = ascii(modemPayload, 15, 20);
        String lengthText = ascii(modemPayload, 35, 3);
        if (!validDestination(destination) || !validId(id) || !lengthText.matches("[0-9]{3}")) return null;
        int bodyLength = Integer.parseInt(lengthText);
        if (bodyLength > MAX_MESSAGE_BYTES || (type == 'A' && bodyLength != 0)) return null;
        int expectedLength = HEADER_BYTES + bodyLength + CRC_BYTES;
        if (packetLength != expectedLength) return null;
        String crcText = ascii(modemPayload, expectedLength - CRC_BYTES, CRC_BYTES);
        if (!crcText.matches("[0-9A-F]{4}")) return null;
        if (crc16(modemPayload, 0, expectedLength - CRC_BYTES) != Integer.parseInt(crcText, 16)) return null;

        String message;
        try {
            message = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(modemPayload, HEADER_BYTES, bodyLength)).toString();
        } catch (CharacterCodingException invalidUtf8) {
            return null;
        }
        return new Packet(type == 'A', destination, id, flags == '1', message);
    }

    static int operationModeForPacket(byte[] packet) {
        if (packet == null || packet.length != MODEM_PAYLOAD_BYTES)
            throw new IllegalArgumentException("Expected fixed 170-byte payload");
        int length = 0;
        while (length < packet.length && packet[length] != 0) length++;
        if (length <= 85) return MODE_85_BYTES;
        if (length <= 128) return MODE_128_BYTES;
        return MODE_170_BYTES;
    }

    private static boolean hasMagic(byte[] bytes) {
        for (int i = 0; i < MAGIC.length; i++) if (bytes[i] != MAGIC[i]) return false;
        return true;
    }

    private static String ascii(byte[] bytes, int offset, int length) {
        for (int i = offset; i < offset + length; i++) if ((bytes[i] & 0x80) != 0) return "";
        return new String(bytes, offset, length, StandardCharsets.US_ASCII);
    }

    private static boolean validDestination(String value) {
        return value != null && value.matches("[A-Z0-9]{1,9}");
    }

    private static boolean validId(String value) {
        return value != null && value.matches("[A-Z2-7]{20}");
    }

    private static boolean containsZero(byte[] bytes) {
        for (byte value : bytes) if (value == 0) return true;
        return false;
    }

    private static int crc16(byte[] bytes, int offset, int length) {
        int crc = 0xFFFF;
        for (int i = offset; i < offset + length; i++) {
            crc ^= (bytes[i] & 0xFF) << 8;
            for (int bit = 0; bit < 8; bit++)
                crc = (crc & 0x8000) != 0 ? ((crc << 1) ^ 0x1021) & 0xFFFF : (crc << 1) & 0xFFFF;
        }
        return crc;
    }
}
