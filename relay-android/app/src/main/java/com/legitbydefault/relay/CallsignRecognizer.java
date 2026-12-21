package com.legitbydefault.relay;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Conservative format classifier for callsigns decoded from CW or speech.
 *
 * This class only recognizes shapes. It does not assert that a callsign is
 * assigned, active, or legally valid; those facts require a current registry.
 */
final class CallsignRecognizer {
    enum Mode { HAM, GMRS, UNKNOWN }
    enum Service { HAM, GMRS, UNRECOGNIZED }

    private static final Pattern GMRS = Pattern.compile("^([A-Z]{4})([0-9]{3})$");
    // Common US amateur format: one/two-letter prefix, call-area digit,
    // one-to-three-letter suffix. Portable designators are parsed separately.
    private static final Pattern HAM = Pattern.compile("^([A-Z]{1,2})([0-9])([A-Z]{1,3})$");
    private static final Pattern PORTABLE = Pattern.compile("^(.+?)/([A-Z0-9]{1,4})$");

    static final class Result {
        final String original;
        final String normalized;
        final Service service;
        final String prefix;
        final String callArea;
        final String suffix;
        final String portableSuffix;

        Result(String original, String normalized, Service service, String prefix,
                String callArea, String suffix, String portableSuffix) {
            this.original = original;
            this.normalized = normalized;
            this.service = service;
            this.prefix = prefix;
            this.callArea = callArea;
            this.suffix = suffix;
            this.portableSuffix = portableSuffix;
        }

        boolean isRecognized() { return service != Service.UNRECOGNIZED; }
    }

    private CallsignRecognizer() { }

    static Result recognize(String value, Mode mode) {
        if (value == null) return unknown(value, "");
        String normalized = value.trim().toUpperCase(Locale.US).replaceAll("\\s+", "");
        if (normalized.isEmpty()) return unknown(value, normalized);

        Matcher gmrs = GMRS.matcher(normalized);
        if ((mode == Mode.GMRS || mode == Mode.UNKNOWN) && gmrs.matches()) {
            return new Result(value, normalized, Service.GMRS,
                    gmrs.group(1), null, gmrs.group(2), null);
        }
        if (mode == Mode.GMRS) return unknown(value, normalized);

        String base = normalized;
        String portable = null;
        Matcher portableMatcher = PORTABLE.matcher(normalized);
        if (portableMatcher.matches()) {
            base = portableMatcher.group(1);
            portable = portableMatcher.group(2);
            // These are common operating designators, not additional callsign
            // characters. Unknown slash suffixes are retained but not guessed.
            if (!(portable.equals("P") || portable.equals("M") ||
                    portable.equals("MM") || portable.equals("AM") ||
                    portable.equals("QRP"))) return unknown(value, normalized);
        }
        Matcher ham = HAM.matcher(base);
        if ((mode == Mode.HAM || mode == Mode.UNKNOWN) && ham.matches()
                && isUsAmateurPrefix(ham.group(1))) {
            return new Result(value, normalized, Service.HAM,
                    ham.group(1), ham.group(2), ham.group(3), portable);
        }
        return unknown(value, normalized);
    }

    /** FCC amateur prefix blocks: K/N/W; AA–AL; KA–KZ; NA–NZ; WA–WZ. */
    private static boolean isUsAmateurPrefix(String prefix) {
        if (prefix.length() == 1)
            return prefix.equals("K") || prefix.equals("N") || prefix.equals("W");
        if (prefix.length() != 2) return false;
        char first = prefix.charAt(0);
        char second = prefix.charAt(1);
        return (first == 'A' && second >= 'A' && second <= 'L')
                || first == 'K' || first == 'N' || first == 'W';
    }

    private static Result unknown(String original, String normalized) {
        return new Result(original, normalized, Service.UNRECOGNIZED,
                null, null, null, null);
    }
}
