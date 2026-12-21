package com.legitbydefault.relay;

import java.util.Locale;

/** Separates local identifier formatting from FCC license verification. */
final class CallsignPolicy {
    private CallsignPolicy() { }

    static String validationError(String value, boolean openMode) {
        if (value == null) value = "";
        String normalized = value.trim().toUpperCase(Locale.US);
        if (normalized.isEmpty() || normalized.length() > 9 ||
                !normalized.matches("[A-Z0-9]+")) {
            return openMode
                    ? "Use 1–9 letters or digits (A–Z, 0–9). The modem cannot encode other characters."
                    : "That identifier does not match a supported common US Amateur or GMRS format. Enable Open mode to use a custom identifier.";
        }
        if (!openMode && !CallsignRecognizer.recognize(normalized,
                CallsignRecognizer.Mode.UNKNOWN).isRecognized()) {
            return "That identifier does not match a supported common US Amateur or GMRS format. Enable Open mode to use a custom identifier.";
        }
        return null;
    }
}
