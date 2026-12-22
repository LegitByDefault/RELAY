package com.legitbydefault.relay;

/** Extracts the root transcript field from Vosk's small JSON result payloads. */
final class VoskResultParser {
    private VoskResultParser() { }

    static String extractText(String resultJson) {
        if (resultJson == null || resultJson.trim().isEmpty()) return "";
        Parser parser = new Parser(resultJson);
        return parser.readRootText();
    }

    private static final class Parser {
        private final String json;
        private int index;

        Parser(String json) { this.json = json; }

        String readRootText() {
            whitespace();
            expect('{');
            whitespace();
            if (take('}')) {
                finish();
                return "";
            }
            while (true) {
                whitespace();
                String key = readString();
                whitespace();
                expect(':');
                whitespace();
                if ("text".equals(key)) {
                    String transcript = readString().trim();
                    whitespace();
                    if (take('}')) {
                        finish();
                        return transcript;
                    }
                    expect(',');
                    skipRemainingMembers();
                    return transcript;
                }
                skipValue();
                whitespace();
                if (take('}')) {
                    finish();
                    return "";
                }
                expect(',');
            }
        }

        private void skipRemainingMembers() {
            while (true) {
                whitespace();
                readString();
                whitespace();
                expect(':');
                whitespace();
                skipValue();
                whitespace();
                if (take('}')) {
                    finish();
                    return;
                }
                expect(',');
            }
        }

        private void skipValue() {
            whitespace();
            if (index >= json.length()) malformed();
            char c = json.charAt(index);
            if (c == '"') {
                readString();
            } else if (c == '{') {
                index++;
                whitespace();
                if (take('}')) return;
                while (true) {
                    whitespace();
                    readString();
                    whitespace();
                    expect(':');
                    skipValue();
                    whitespace();
                    if (take('}')) return;
                    expect(',');
                }
            } else if (c == '[') {
                index++;
                whitespace();
                if (take(']')) return;
                while (true) {
                    skipValue();
                    whitespace();
                    if (take(']')) return;
                    expect(',');
                }
            } else {
                int start = index;
                while (index < json.length() && ",}] \t\r\n".indexOf(json.charAt(index)) < 0) index++;
                String literal = json.substring(start, index);
                if (!"true".equals(literal) && !"false".equals(literal) &&
                        !"null".equals(literal) && !literal.matches("-?(0|[1-9][0-9]*)(\\.[0-9]+)?([eE][+-]?[0-9]+)?")) {
                    malformed();
                }
            }
        }

        private String readString() {
            expect('"');
            StringBuilder decoded = new StringBuilder();
            while (index < json.length()) {
                char c = json.charAt(index++);
                if (c == '"') return decoded.toString();
                if (c < 0x20) malformed();
                if (c != '\\') {
                    decoded.append(c);
                    continue;
                }
                if (index >= json.length()) malformed();
                char escaped = json.charAt(index++);
                switch (escaped) {
                    case '"': decoded.append('"'); break;
                    case '\\': decoded.append('\\'); break;
                    case '/': decoded.append('/'); break;
                    case 'b': decoded.append((char) 8); break;
                    case 'f': decoded.append((char) 12); break;
                    case 'n': decoded.append((char) 10); break;
                    case 'r': decoded.append((char) 13); break;
                    case 't': decoded.append((char) 9); break;
                    case 'u':
                        if (index + 4 > json.length()) malformed();
                        try {
                            decoded.append((char) Integer.parseInt(json.substring(index, index + 4), 16));
                        } catch (NumberFormatException invalidEscape) {
                            throw new IllegalArgumentException("Vosk returned malformed Unicode escape", invalidEscape);
                        }
                        index += 4;
                        break;
                    default: malformed();
                }
            }
            malformed();
            return "";
        }

        private void finish() {
            whitespace();
            if (index != json.length()) malformed();
        }

        private void whitespace() {
            while (index < json.length()) {
                char c = json.charAt(index);
                // JSON permits only space, tab, line feed, and carriage return.
                if (c != ' ' && c != '\t' && c != '\n' && c != '\r') break;
                index++;
            }
        }

        private boolean take(char expected) {
            if (index < json.length() && json.charAt(index) == expected) {
                index++;
                return true;
            }
            return false;
        }

        private void expect(char expected) {
            if (!take(expected)) malformed();
        }

        private void malformed() {
            throw new IllegalArgumentException("Vosk returned malformed result JSON");
        }
    }
}
