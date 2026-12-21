package com.legitbydefault.relay;

/** Extracts the transcript field from Vosk's small JSON result payloads. */
final class VoskResultParser {
    private VoskResultParser() { }

    static String extractText(String resultJson) {
        if (resultJson == null || resultJson.trim().isEmpty()) return "";
        String json = resultJson.trim();
        if (json.charAt(0) != '{' || json.charAt(json.length() - 1) != '}') {
            throw new IllegalArgumentException("Vosk returned malformed result JSON");
        }

        int key = json.indexOf("\"text\"");
        if (key < 0) return "";
        int colon = key + 6;
        while (colon < json.length() && Character.isWhitespace(json.charAt(colon))) colon++;
        if (colon >= json.length() || json.charAt(colon) != ':') {
            throw new IllegalArgumentException("Vosk returned malformed result JSON");
        }
        int value = colon + 1;
        while (value < json.length() && Character.isWhitespace(json.charAt(value))) value++;
        if (value >= json.length() || json.charAt(value) != '"') {
            throw new IllegalArgumentException("Vosk transcript field is not a string");
        }

        StringBuilder decoded = new StringBuilder();
        for (int i = value + 1; i < json.length(); i++) {
            char c = json.charAt(i);
            if (c == '"') return decoded.toString().trim();
            if (c < 0x20) {
                throw new IllegalArgumentException("Vosk returned malformed result JSON");
            }
            if (c != '\\') {
                decoded.append(c);
                continue;
            }
            if (++i >= json.length()) {
                throw new IllegalArgumentException("Vosk returned malformed result JSON");
            }
            char escaped = json.charAt(i);
            switch (escaped) {
                case '"': decoded.append('"'); break;
                case '\\': decoded.append('\\'); break;
                case '/': decoded.append('/'); break;
                case 'b': decoded.append('\b'); break;
                case 'f': decoded.append('\f'); break;
                case 'n': decoded.append('\n'); break;
                case 'r': decoded.append('\r'); break;
                case 't': decoded.append('\t'); break;
                case 'u':
                    if (i + 4 >= json.length()) {
                        throw new IllegalArgumentException("Vosk returned malformed Unicode escape");
                    }
                    try {
                        decoded.append((char) Integer.parseInt(json.substring(i + 1, i + 5), 16));
                    } catch (NumberFormatException malformed) {
                        throw new IllegalArgumentException("Vosk returned malformed Unicode escape", malformed);
                    }
                    i += 4;
                    break;
                default:
                    throw new IllegalArgumentException("Vosk returned malformed string escape");
            }
        }
        throw new IllegalArgumentException("Vosk returned unterminated transcript JSON string");
    }
}
