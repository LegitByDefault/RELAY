package com.legitbydefault.relay;

import static org.junit.Assert.*;
import java.util.Set;
import org.junit.Test;

public class SpokenCallsignParserTest {
    @Test public void extractsCompactGmrsCallsign() {
        Set<String> found = SpokenCallsignParser.extractCandidates(
                "The station identified as SYKE452 this morning",
                CallsignRecognizer.Mode.GMRS);
        assertTrue(found.contains("SYKE452"));
    }

    @Test public void decodesNatoPhoneticSpellingAndSpokenDigits() {
        Set<String> found = SpokenCallsignParser.extractCandidates(
                "Sierra Yankee Kilo Echo Four Five Two",
                CallsignRecognizer.Mode.GMRS);
        assertTrue(found.contains("SYKE452"));
    }

    @Test public void combinesFourLetterPrefixWithSpokenDigits() {
        Set<String> found = SpokenCallsignParser.extractCandidates(
                "SYKE four five two", CallsignRecognizer.Mode.GMRS);
        assertTrue(found.contains("SYKE452"));
    }

    @Test public void combinesFourLetterPrefixWithGroupedDigitSuffix() {
        assertTrue(SpokenCallsignParser.extractCandidates(
                "station SYKE 452", CallsignRecognizer.Mode.GMRS).contains("SYKE452"));
        assertTrue(SpokenCallsignParser.extractCandidates(
                "station SYKE-452", CallsignRecognizer.Mode.GMRS).contains("SYKE452"));
    }

    @Test public void avoidsTreatingCommonSentenceWordAsGmrsPrefix() {
        assertFalse(SpokenCallsignParser.extractCandidates(
                "please call 452", CallsignRecognizer.Mode.GMRS).contains("CALL452"));
        assertFalse(SpokenCallsignParser.extractCandidates(
                "please call four five two", CallsignRecognizer.Mode.GMRS).contains("CALL452"));
    }

    @Test public void acceptsSpelledCharactersAndDigitWords() {
        Set<String> found = SpokenCallsignParser.extractCandidates(
                "S Y K E 4 5 2",
                CallsignRecognizer.Mode.GMRS);
        assertTrue(found.contains("SYKE452"));
    }

    @Test public void decodesCommonRadioNumberPronunciations() {
        Set<String> found = SpokenCallsignParser.extractCandidates(
                "Kilo Lima Four Romeo Charlie Sierra",
                CallsignRecognizer.Mode.HAM);
        assertTrue(found.contains("KL4RCS"));
    }

    @Test public void respectsSelectedServiceMode() {
        assertTrue(SpokenCallsignParser.extractCandidates(
                "SYKE452", CallsignRecognizer.Mode.GMRS).contains("SYKE452"));
        assertFalse(SpokenCallsignParser.extractCandidates(
                "SYKE452", CallsignRecognizer.Mode.HAM).contains("SYKE452"));
    }

    @Test public void ignoresOrdinaryWordsAndMalformedCandidates() {
        Set<String> found = SpokenCallsignParser.extractCandidates(
                "hello there this is radio check", CallsignRecognizer.Mode.UNKNOWN);
        assertTrue(found.isEmpty());
        assertTrue(SpokenCallsignParser.extractCandidates(
                "Sierra Yankee Kilo Echo Four Five", CallsignRecognizer.Mode.GMRS).isEmpty());
    }

    @Test public void handlesNullAndEmptyTranscripts() {
        assertTrue(SpokenCallsignParser.extractCandidates(
                null, CallsignRecognizer.Mode.UNKNOWN).isEmpty());
        assertTrue(SpokenCallsignParser.extractCandidates(
                "   ", CallsignRecognizer.Mode.UNKNOWN).isEmpty());
    }
}
