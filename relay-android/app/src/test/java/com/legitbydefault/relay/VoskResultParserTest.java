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
    public void decodesJsonEscapes() {
        assertEquals("alpha \"bravo\" charlie",
                VoskResultParser.extractText("{\"text\":\"alpha \\\"bravo\\\" charlie\"}"));
        assertEquals("sierra", VoskResultParser.extractText("{\"text\":\"\\u0073ierra\"}"));
    }

    @Test
    public void ignoresTextKeysInsideEarlierStringValues() {
        assertEquals("actual transcript", VoskResultParser.extractText(
                "{\"partial\":\"embedded {\\\"text\\\":\\\"not the transcript\\\"}\",\"text\":\"actual transcript\"}"));
    }

    @Test
    public void ignoresNestedTextFields() {
        assertEquals("", VoskResultParser.extractText(
                "{\"result\":{\"text\":\"nested only\"}}"));
    }

    @Test
    public void rejectsTrailingGarbageAndMalformedMembers() {
        assertMalformed("{\"text\":\"valid\"} trailing");
        assertMalformed("{\"result\":1,}");
        assertMalformed("{\"text\":\"valid\",}");
    }

    @Test
    public void malformedJsonIsRejected() {
        assertMalformed("{not-json");
    }

    @Test
    public void rejectsWhitespaceOutsideJsonGrammar() {
        assertMalformed("{" + ((char) 0x2003) + "\"text\":\"not valid JSON\"}");
        assertMalformed("{" + ((char) 0x000B) + "\"text\":\"not valid JSON\"}");
    }

    private static void assertMalformed(String json) {
        try {
            VoskResultParser.extractText(json);
            fail("Malformed JSON must not be treated as a transcript");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("malformed"));
        }
    }
}
