package com.legitbydefault.relay;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class VoskSpeechEngineTest {
    @Test
    public void replacesLowConfidenceWordsWithUnknown() {
        String json = "{\"result\":["
                + "{\"conf\":0.97,\"start\":0.0,\"end\":0.3,\"word\":\"sierra\"},"
                + "{\"conf\":0.34,\"start\":0.4,\"end\":0.7,\"word\":\"yankee\"},"
                + "{\"conf\":0.91,\"start\":0.8,\"end\":1.0,\"word\":\"kilo\"}],"
                + "\"text\":\"sierra yankee kilo\"}";
        assertEquals("sierra [unknown] kilo", VoskSpeechEngine.transcriptWithUnknowns(json));
    }

    @Test
    public void usesPlainTranscriptWhenWordConfidenceIsUnavailable() {
        assertEquals("sierra yankee kilo",
                VoskSpeechEngine.transcriptWithUnknowns("{\"text\":\"sierra yankee kilo\"}"));
        assertEquals("sierra yankee kilo",
                VoskSpeechEngine.transcriptWithUnknowns("{\"result\":[],\"text\":\"sierra yankee kilo\"}"));
    }

    @Test
    public void missingWordConfidenceDefaultsToAccepted() {
        String json = "{\"result\":[{\"word\":\"sierra\"}],\"text\":\"sierra\"}";
        assertEquals("sierra", VoskSpeechEngine.transcriptWithUnknowns(json));
    }
}
