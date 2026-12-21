package com.legitbydefault.relay;

import static org.junit.Assert.*;

import org.junit.Test;

public class VoskResultParserTest {
    @Test
    public void extractsFinalTranscript() {
        assertEquals("sierra yankee kilo echo four five two",
                VoskResultParser.extractText("{\"text\":\"sierra yankee kilo echo four five two\"}"));
    }

    @Test
    public void missingOrEmptyTextIsIgnored() {
        assertEquals("", VoskResultParser.extractText("{\"result\":[]}"));
        assertEquals("", VoskResultParser.extractText("{\"text\":\"\"}"));
        assertEquals("", VoskResultParser.extractText(null));
    }

    @Test
    public void malformedJsonIsRejected() {
        try {
            VoskResultParser.extractText("{not-json");
            fail("Malformed JSON must not be treated as a transcript");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("malformed"));
        }
    }
}
