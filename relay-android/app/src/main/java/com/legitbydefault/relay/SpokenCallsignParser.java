package com.legitbydefault.relay;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extracts callsign-shaped candidates from speech-recognition transcripts.
 *
 * This is deliberately a candidate extractor, not an identity verifier. The
 * runtime corroborates candidates across independent utterances. This checks
 * callsign format only; FCC assignment and license status require a separate
 * registry lookup and are not established by speech recognition.
 */
final class SpokenCallsignParser {
    private static final Pattern TOKENS = Pattern.compile("[A-Z0-9]+(?:-[A-Z0-9]+)*");
    private static final Map<String, String> SPOKEN_CHARACTERS = new HashMap<>();
    // Avoid treating common sentence words such as "CALL 452" as a GMRS ID.
    private static final Set<String> COMMON_WORD_PREFIXES = new HashSet<>(java.util.Arrays.asList(
            "BACK", "CALL", "COPY", "DOWN", "FROM", "GOOD", "HAVE", "HERE",
            "JUST", "LIKE", "NAME", "NEXT", "OVER", "READ", "SEND", "STOP",
            "TEST", "THAT", "THEN", "THIS", "TIME", "WELL", "WHAT", "WHEN",
            "WILL", "WITH", "YOUR", "HELP", "WIND", "ROAD", "FIRE", "SAFE"));

    static {
        addLetters("ALFA", "A"); addLetters("ALPHA", "A");
        addLetters("BRAVO", "B"); addLetters("CHARLIE", "C");
        addLetters("DELTA", "D"); addLetters("ECHO", "E");
        addLetters("FOXTROT", "F"); addLetters("GOLF", "G");
        addLetters("HOTEL", "H"); addLetters("INDIA", "I");
        addLetters("JULIET", "J"); addLetters("JULIETT", "J");
        addLetters("KILO", "K"); addLetters("LIMA", "L");
        addLetters("MIKE", "M"); addLetters("NOVEMBER", "N");
        addLetters("OSCAR", "O"); addLetters("PAPA", "P");
        addLetters("QUEBEC", "Q"); addLetters("ROMEO", "R");
        addLetters("SIERRA", "S"); addLetters("TANGO", "T");
        addLetters("UNIFORM", "U"); addLetters("VICTOR", "V");
        addLetters("WHISKEY", "W"); addLetters("WHISKY", "W");
        addLetters("XRAY", "X"); addLetters("X-RAY", "X");
        addLetters("YANKEE", "Y"); addLetters("ZULU", "Z");
        String[] digits = {"ZERO", "ONE", "TWO", "THREE", "FOUR",
                "FIVE", "SIX", "SEVEN", "EIGHT", "NINE"};
        for (int i = 0; i < digits.length; i++) SPOKEN_CHARACTERS.put(digits[i], String.valueOf(i));
        SPOKEN_CHARACTERS.put("OH", "0");
        SPOKEN_CHARACTERS.put("ESS", "S");
        SPOKEN_CHARACTERS.put("EFF", "F");
        SPOKEN_CHARACTERS.put("TREE", "3");
        SPOKEN_CHARACTERS.put("FOWER", "4");
        SPOKEN_CHARACTERS.put("NINER", "9");
    }

    private SpokenCallsignParser() { }

    private static void addLetters(String word, String letter) {
        SPOKEN_CHARACTERS.put(word, letter);
    }

    /**
     * Returns unique, normalized US amateur/GMRS callsign candidates in
     * transcript order. It accepts compact tokens (e.g. SYKE452), spaced
     * characters (S Y K E 4 5 2), and NATO-style spoken spelling.
     */
    static Set<String> extractCandidates(String transcript, CallsignRecognizer.Mode mode) {
        LinkedHashSet<String> found = new LinkedHashSet<>();
        if (transcript == null || transcript.trim().isEmpty()) return found;

        String upper = transcript.toUpperCase(Locale.US);
        Matcher matcher = TOKENS.matcher(upper);
        java.util.ArrayList<String> tokens = new java.util.ArrayList<>();
        while (matcher.find()) {
            String token = matcher.group();
            // Keep a hyphenated GMRS ID intact for the compact-token pass.
            // For everything else, treat hyphens as speech-token separators:
            // recognizers commonly emit NATO spelling with punctuation.
            if (token.matches("[A-Z]{4}-[0-9]{3}") || "X-RAY".equals(token)) {
                tokens.add(token);
            } else {
                String[] parts = token.split("-");
                for (int partIndex = 0; partIndex < parts.length; partIndex++) {
                    if (parts[partIndex].isEmpty()) continue;
                    // Preserve X-RAY even when the recognizer hyphenates an
                    // entire phonetic callsign, not just the individual word.
                    if ("X".equals(parts[partIndex]) && partIndex + 1 < parts.length
                            && "RAY".equals(parts[partIndex + 1])) {
                        tokens.add("X-RAY");
                        partIndex++;
                    } else {
                        tokens.add(parts[partIndex]);
                    }
                }
            }
        }

        // First accept compact callsigns that appear as individual transcript tokens.
        for (int i = 0; i < tokens.size(); i++) {
            String token = tokens.get(i);
            addIfRecognized(found, token, mode);

            // Speech engines sometimes separate a four-letter GMRS prefix from
            // its three-digit suffix, or insert a hyphen between the two.
            if (token.matches("[A-Z]{4}-[0-9]{3}") && isPossibleGmrsPrefix(token.substring(0, 4))) {
                addIfRecognized(found, token.replace("-", ""), mode);
            } else if (isPossibleGmrsPrefix(token) && i + 1 < tokens.size()
                    && tokens.get(i + 1).matches("[0-9]{3}")) {
                addIfRecognized(found, token + tokens.get(i + 1), mode);
            }
        }

        // Then decode runs of phonetic words, individual letters and digits.
        // Unknown ordinary words break a run rather than being guessed as letters.
        StringBuilder run = new StringBuilder();
        for (int i = 0; i < tokens.size(); i++) {
            String token = tokens.get(i);
            String decoded = SPOKEN_CHARACTERS.get(token);
            // Some US-English speech models transcribe the spoken digit "four"
            // as the homophone "for". Accept that spelling only in the final
            // numeric portion of a four-letter GMRS candidate.
            if (decoded == null && "FOR".equals(token) && run.length() == 4
                    && run.toString().matches("[A-Z]{4}")
                    && (mode == CallsignRecognizer.Mode.GMRS || mode == CallsignRecognizer.Mode.UNKNOWN))
                decoded = "4";
            if (decoded == null && token.matches("[A-Z0-9]")) decoded = token;
            // Preserve an unspelled GMRS prefix only when an actual three-digit
            // spoken suffix follows it. Ordinary words such as HELP are not prefixes.
            if (decoded == null && isPossibleGmrsPrefix(token)
                    && hasThreeDigitSuffix(tokens, i + 1)) decoded = token;
            if (decoded == null) {
                addIfRecognized(found, run.toString(), mode);
                run.setLength(0);
                continue;
            }
            if (run.length() + decoded.length() > 9) {
                addIfRecognized(found, run.toString(), mode);
                run.setLength(0);
            }
            run.append(decoded);
        }
        addIfRecognized(found, run.toString(), mode);
        return found;
    }

    private static boolean isPossibleGmrsPrefix(String token) {
        return token != null && token.matches("[A-Z]{4}")
                && !COMMON_WORD_PREFIXES.contains(token);
    }

    private static boolean hasThreeDigitSuffix(java.util.List<String> tokens, int start) {
        if (start >= tokens.size()) return false;
        if (tokens.get(start).matches("[0-9]{3}")) return true;
        if (start + 2 >= tokens.size()) return false;
        for (int i = start; i < start + 3; i++) {
            String token = tokens.get(i);
            String digit = SPOKEN_CHARACTERS.get(token);
            // "For" is a common ASR homophone for the first GMRS digit, four.
            if (digit == null && i == start && "FOR".equals(token)) digit = "4";
            if (digit == null || !digit.matches("[0-9]")) return false;
        }
        return true;
    }

    private static void addIfRecognized(Set<String> found, String candidate,
            CallsignRecognizer.Mode mode) {
        if (candidate == null || candidate.isEmpty()) return;
        CallsignRecognizer.Result result = CallsignRecognizer.recognize(candidate, mode);
        if (result.isRecognized()) found.add(result.normalized);
    }
}
