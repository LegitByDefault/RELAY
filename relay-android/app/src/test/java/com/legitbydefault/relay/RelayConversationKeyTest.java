package com.legitbydefault.relay;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class RelayConversationKeyTest {
    @Test
    public void normalizesCaseAndWhitespace() {
        assertEquals("SYKE452", RelayConversationKey.normalize("  syke452  "));
    }

    @Test
    public void nullAndBlankRemainEmpty() {
        assertEquals("", RelayConversationKey.normalize(null));
        assertEquals("", RelayConversationKey.normalize("  "));
    }
}
