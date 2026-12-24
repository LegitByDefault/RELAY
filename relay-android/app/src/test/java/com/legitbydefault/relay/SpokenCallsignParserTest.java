package com.legitbydefault.relay;

import static org.junit.Assert.*;
import java.util.Set;
import org.junit.Test;

public class SpokenCallsignParserTest {
    @Test public void recognizesCompactGmrsExample() {
        Set<String> calls = SpokenCallsignParser.extractCandidates(
                "Station SYKE452 is calling", CallsignRecognizer.Mode.GMRS);
        assertTrue(calls.contains("SYKE452"));
    }

    @Test public void joinsSeparatedAndHyphenatedGmrsTokens() {
        assertTrue(SpokenCallsignParser.extractCandidates("SYKE 452",
                CallsignRecognizer.Mode.GMRS).contains("SYKE452"));
        assertTrue(SpokenCallsignParser.extractCandidates("SYKE-452",
                CallsignRecognizer.Mode.GMRS).contains("SYKE452"));
    }

    @Test public void decodesNatoSpellingAndSpokenDigitsForHam() {
        Set<String> calls = SpokenCallsignParser.extractCandidates(
                "KILO ONE ALFA BRAVO CHARLIE", CallsignRecognizer.Mode.HAM);
        assertTrue(calls.contains("K1ABC"));
    }

    @Test public void recognizesFourTranscribedAsForInGmrsNumericSuffix() {
        Set<String> calls = SpokenCallsignParser.extractCandidates(
                "ABCD for six three", CallsignRecognizer.Mode.GMRS);
        assertTrue(calls.contains("ABCD463"));
    }

    @Test public void decodesIndividuallySpokenLettersAndDigits() {
        Set<String> calls = SpokenCallsignParser.extractCandidates(
                "S Y K E FOUR FIVE TWO", CallsignRecognizer.Mode.GMRS);
        assertTrue(calls.contains("SYKE452"));
    }

    @Test public void doesNotTreatArbitraryFourLetterWordsAsSpokenPrefixes() {
        for (String word : new String[] {"HELP", "WIND", "ROAD", "FIRE", "SAFE"}) {
            assertFalse(word, SpokenCallsignParser.extractCandidates(
                    word + " FOUR FIVE TWO", CallsignRecognizer.Mode.GMRS).contains(word + "452"));
        }
    }

    @Test public void acceptsUnspelledPrefixWhenThreeSpokenDigitsFollow() {
        assertTrue(SpokenCallsignParser.extractCandidates(
                "SYKE FOUR FIVE TWO", CallsignRecognizer.Mode.GMRS).contains("SYKE452"));
    }

    @Test public void rejectsCommonWordsFollowedByThreeDigits() {
        for (String word : new String[] {"CALL", "COPY", "OVER", "THIS", "YOUR"}) {
            assertFalse(word, SpokenCallsignParser.extractCandidates(
                    word + " 452", CallsignRecognizer.Mode.GMRS).contains(word + "452"));
        }
    }

    @Test public void respectsSelectedServiceMode() {
        assertTrue(SpokenCallsignParser.extractCandidates(
                "KILO ONE ALFA BRAVO CHARLIE", CallsignRecognizer.Mode.GMRS).isEmpty());
        assertTrue(SpokenCallsignParser.extractCandidates(
                "SYKE452", CallsignRecognizer.Mode.HAM).isEmpty());
    }

    @Test public void ignoresNullAndEmptyTranscripts() {
        assertTrue(SpokenCallsignParser.extractCandidates(
                null, CallsignRecognizer.Mode.UNKNOWN).isEmpty());
        assertTrue(SpokenCallsignParser.extractCandidates(
                "   ", CallsignRecognizer.Mode.UNKNOWN).isEmpty());
    }
    @Test public void decodesHyphenSeparatedNatoSpelling() {
        Set<String> calls = SpokenCallsignParser.extractCandidates(
                "SIERRA-YANKEE-KILO-ECHO-FOUR-FIVE-TWO",
                CallsignRecognizer.Mode.GMRS);
        assertTrue(calls.contains("SYKE452"));
    }

    @Test public void stillAcceptsHyphenatedCompactGmrsCallsign() {
        Set<String> calls = SpokenCallsignParser.extractCandidates(
                "SYKE-452", CallsignRecognizer.Mode.GMRS);
        assertTrue(calls.contains("SYKE452"));
    }

    @Test public void decodesMixedPunctuationWithoutJoiningUnrelatedWords() {
        Set<String> calls = SpokenCallsignParser.extractCandidates(
                "Station: SIERRA, YANKEE, KILO, ECHO; FOUR, FIVE, TWO. Over.",
                CallsignRecognizer.Mode.GMRS);
        assertTrue(calls.contains("SYKE452"));
        assertFalse(calls.contains("OVER452"));
    }

    @Test public void preservesHyphenatedXrayPhoneticWord() {
        Set<String> calls = SpokenCallsignParser.extractCandidates(
                "KILO ONE X-RAY BRAVO CHARLIE", CallsignRecognizer.Mode.HAM);
        assertTrue(calls.contains("K1XBC"));
    }

    @Test public void preservesXrayWhenEntirePhoneticCallsignIsHyphenated() {
        Set<String> calls = SpokenCallsignParser.extractCandidates(
                "KILO-ONE-X-RAY-BRAVO-CHARLIE", CallsignRecognizer.Mode.HAM);
        assertTrue(calls.contains("K1XBC"));
    }

}
