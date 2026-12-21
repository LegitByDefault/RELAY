package com.legitbydefault.relay;

import java.util.Locale;

/** Separates local identifier formatting from FCC license verification. */
final class CallsignPolicy {
    private CallsignPolicy() { }

    static boolean isValid(String value, boolean openMode) {
        if (value == null) return false;
        String normalized = value.trim().toUpperCase(Locale.US);
        if (normalized.isEmpty() || normalized.length() > 9 ||
                !normalized.matches("[A-Z0-9]+")) return false;
        return openMode || CallsignRecognizer.recognize(normalized,
                CallsignRecognizer.Mode.UNKNOWN).isRecognized();
    }
}
