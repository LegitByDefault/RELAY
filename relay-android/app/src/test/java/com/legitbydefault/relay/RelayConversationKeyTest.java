package com.legitbydefault.relay;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class RelayConversationKeyTest {
    private static final String DIRECT = "Sent direct to ";
    private static final String WAITING = "Awaiting delivery confirmation from ";

    @Test
    public void normalizesCaseAndWhitespace() {
        assertEquals("SYKE452", RelayConversationKey.normalize("  syke452  "));
    }

    @Test
    public void nullAndBlankRemainEmpty() {
        assertEquals("", RelayConversationKey.normalize(null));
        assertEquals("", RelayConversationKey.normalize("  "));
    }

    @Test
    public void incomingAndRepeatedRowsUseTheirCallsignColumn() {
        assertEquals("SYKE452", RelayConversationKey.fromLog(
                "2026-12-22 10:00:00 - syke452 - Received:\\nhello", DIRECT, WAITING));
        assertEquals("SYKE452", RelayConversationKey.fromLog(
                "2026-12-22 10:00:00 - syke452 - Repeated:\\nhello", DIRECT, WAITING));
    }

    @Test
    public void directSendRowsUseRemoteDestinationRatherThanLocalSender() {
        assertEquals("SYKE452", RelayConversationKey.fromLog(
                "2026-12-22 10:00:00 - MYCALL - " + DIRECT + "syke452:\\nhello", DIRECT, WAITING));
    }

    @Test
    public void deliveryWaitingRowsUseRemoteDestination() {
        assertEquals("SYKE452", RelayConversationKey.fromLog(
                "2026-12-22 10:00:00 - MYCALL - " + WAITING + "syke452", DIRECT, WAITING));
    }

    @Test
    public void ordinaryStatusRowsUseTheirCallsignColumn() {
        assertEquals("MYCALL", RelayConversationKey.fromLog(
                "2026-12-22 10:00:00 - mycall - Delivery confirmed", DIRECT, WAITING));
    }

    @Test
    public void malformedRowsDoNotCreateConversations() {
        assertEquals("", RelayConversationKey.fromLog(null, DIRECT, WAITING));
        assertEquals("", RelayConversationKey.fromLog("not a history row", DIRECT, WAITING));
    }
}
