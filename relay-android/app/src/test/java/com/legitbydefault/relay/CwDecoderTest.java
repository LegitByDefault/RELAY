package com.legitbydefault.relay;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Random;
import org.junit.Test;

public class CwDecoderTest {
    private static final int RATE = 8000;
    private static final int FRAME = 160;
    private static final String CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789/";
    private static final String[] CODES = {
        ".-", "-...", "-.-.", "-..", ".", "..-.", "--.", "....", "..", ".---",
        "-.-", ".-..", "--", "-.", "---", ".--.", "--.-", ".-.", "...", "-",
        "..-", "...-", ".--", "-..-", "-.--", "--..", "-----", ".----", "..---",
        "...--", "....-", ".....", "-....", "--...", "---..", "----.", "-..-."
    };

    @Test public void decodesAllDashCharacterO() {
        System.out.println("CW_TEST_START decodesAllDashCharacterO");
        assertEquals("O", decode("O", 20, 0));
    }

    @Test public void decodesAllDotCharacterS() {
        System.out.println("CW_TEST_START decodesAllDotCharacterS");
        assertEquals("S", decode("S", 20, 0));
    }

    @Test public void decodesAcrossConfiguredToneRange() {
        System.out.println("CW_TEST_START decodesAcrossConfiguredToneRange");
        for (int toneHz : new int[] {300, 350, 700, 1150, 1200}) {
            String actual = decode("K6GWE", 20, 150, toneHz);
            assertTrue("tone " + toneHz + " Hz decoded=[" + actual + "]", "K6GWE".equals(actual));
        }
    }

    @Test public void decodesMixedCallsignAtSeveralSpeeds() {
        System.out.println("CW_TEST_START decodesMixedCallsignAtSeveralSpeeds");
        for (int wpm : new int[] {10, 15, 20, 25, 30, 35, 40}) {
            String actual = decode("K6GWE", wpm, 150);
            System.out.println("CW_DIAG wpm=" + wpm + " decoded=[" + actual + "]");
            assertTrue("K6GWE at " + wpm + " WPM decoded=[" + actual + "]", "K6GWE".equals(actual));
        }
    }

    @Test public void decodesEverySupportedLetterAndDigitInOneTransmission() {
        System.out.println("CW_TEST_START decodesEverySupportedLetterAndDigitInOneTransmission");
        String identifierAlphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        assertEquals(identifierAlphabet, decode(identifierAlphabet, 20, 150));
    }

    @Test public void decodesWordSpacing() {
        System.out.println("CW_TEST_START decodesWordSpacing");
        assertEquals("CQ CQ", decode("CQ CQ", 20, 150));
        assertEquals("CQ CQ", decode("CQ CQ", 35, 150));
    }

    @Test public void decodesPortableCallsign() {
        System.out.println("CW_TEST_START decodesPortableCallsign");
        assertEquals("K6GWE/P", decode("K6GWE/P", 20, 150));
        assertEquals("K6GWE/P", decode("K6GWE/P", 35, 150));
    }

    @Test public void decodesStereoLeftRightAndSummedChannels() {
        System.out.println("CW_TEST_START decodesStereoLeftRightAndSummedChannels");
        for (int channel : new int[] {1, 2, 3}) {
            String actual = decodeStereo("K6GWE", 20, channel);
            assertTrue("stereo channel " + channel + " decoded=[" + actual + "]", "K6GWE".equals(actual));
        }
    }

    @Test public void decodesCallsignAcrossBriefTenMillisecondCarrierDropouts() {
        System.out.println("CW_TEST_START decodesCallsignAcrossBriefTenMillisecondCarrierDropouts");
        CwDecoder decoder = new CwDecoder();
        Signal signal = new Signal(decoder, 150, 700);
        int dit = 60;
        for (int c = 0; c < "K6GWE".length(); c++) {
            if (c > 0) signal.silence(3 * dit);
            String code = CODES[CHARS.indexOf("K6GWE".charAt(c))];
            for (int mark = 0; mark < code.length(); mark++) {
                if (mark > 0) signal.silence(dit);
                if (code.charAt(mark) == '-') signal.toneWithBriefDropout(3 * dit);
                else signal.tone(dit);
            }
        }
        signal.silence(2300);
        signal.finish();
        assertEquals("K6GWE", decoder.getText().trim());
    }

    @Test public void rejectsCallsignWhenDashHasThirtyMillisecondCarrierDropout() {
        System.out.println("CW_TEST_START rejectsCallsignWhenDashHasThirtyMillisecondCarrierDropout");
        CwDecoder decoder = new CwDecoder();
        Signal signal = new Signal(decoder, 150, 700);
        int dit = 60;
        String message = "K6GWE";
        for (int c = 0; c < message.length(); c++) {
            if (c > 0) signal.silence(3 * dit);
            String code = CODES[CHARS.indexOf(message.charAt(c))];
            for (int mark = 0; mark < code.length(); mark++) {
                if (mark > 0) signal.silence(dit);
                if (code.charAt(mark) == '-') signal.toneWithDropout(3 * dit, 30);
                else signal.tone(dit);
            }
        }
        signal.silence(2300);
        signal.finish();
        assertTrue("a multi-frame carrier dropout must not be bridged into K6GWE: "
                + decoder.getDebug(), ! "K6GWE".equals(decoder.getText().trim()));
    }

    @Test public void rejectsMorsePatternOutsideConfiguredToneBand() {
        System.out.println("CW_TEST_START rejectsMorsePatternOutsideConfiguredToneBand");
        assertTrue("out-of-band Morse must not decode: " + decode("K6GWE", 20, 150, 1800),
                decode("K6GWE", 20, 150, 1800).isEmpty());
    }

    @Test public void rejectsCallsignWhenCarrierFrequencyJumpsBetweenMarks() {
        System.out.println("CW_TEST_START rejectsCallsignWhenCarrierFrequencyJumpsBetweenMarks");
        CwDecoder decoder = new CwDecoder();
        Signal signal = new Signal(decoder, 100, 500);
        int dit = 60;
        String message = "K6GWE";
        int markIndex = 0;
        for (int c = 0; c < message.length(); c++) {
            if (c > 0) signal.silence(3 * dit);
            String code = CODES[CHARS.indexOf(message.charAt(c))];
            for (int mark = 0; mark < code.length(); mark++) {
                if (mark > 0) signal.silence(dit);
                signal.toneAtFrequency(code.charAt(mark) == '-' ? 3 * dit : dit,
                        (markIndex++ % 2 == 0) ? 500 : 1100);
            }
        }
        signal.silence(2300);
        signal.finish();
        assertTrue("a rapidly changing carrier must not be accepted as one station: "
                + decoder.getDebug(), decoder.getText().trim().isEmpty());
    }

    @Test public void rejectsUnmodulatedCarrierWithoutMorseTiming() {
        CwDecoder decoder = new CwDecoder();
        Signal signal = new Signal(decoder, 150, 700);
        signal.tone(1800);
        signal.silence(2300);
        signal.finish();
        assertTrue("continuous carrier must not become a callsign: " + decoder.getDebug(),
                decoder.getText().isEmpty());
    }

    @Test public void decodesCallsignWithStrongBroadbandNoise() {
        System.out.println("CW_TEST_START decodesCallsignWithStrongBroadbandNoise");
        assertEquals("K6GWE", decode("K6GWE", 20, 900));
    }

    @Test public void rejectsStrongBroadbandNoiseOnly() {
        System.out.println("CW_TEST_START rejectsStrongBroadbandNoiseOnly");
        CwDecoder decoder = new CwDecoder();
        Random random = new Random(1701);
        for (int i = 0; i < 400; i++) {
            short[] frame = new short[FRAME];
            for (int j = 0; j < FRAME; j++) frame[j] = (short)(random.nextGaussian() * 1800);
            decoder.process(frame, FRAME, 0, RATE);
        }
        assertTrue("strong broadband noise must not decode: " + decoder.getDebug(),
                decoder.getText().isEmpty());
    }

    @Test public void rejectsNoiseOnlyInput() {
        System.out.println("CW_TEST_START rejectsNoiseOnlyInput");
        CwDecoder decoder = new CwDecoder();
        Random random = new Random(17);
        for (int i = 0; i < 400; i++) {
            short[] frame = new short[FRAME];
            for (int j = 0; j < FRAME; j++) frame[j] = (short)(random.nextGaussian() * 500);
            decoder.process(frame, FRAME, 0, RATE);
        }
        assertTrue(decoder.getText().isEmpty());
    }

    private static String decodeStereo(String message, int wpm, int channel) {
        CwDecoder decoder = new CwDecoder();
        StereoSignal signal = new StereoSignal(decoder, channel);
        int dit = (int)Math.round(1200.0 / wpm);
        for (int c = 0; c < message.length(); c++) {
            if (c > 0) signal.silence(3 * dit);
            String code = CODES[CHARS.indexOf(message.charAt(c))];
            for (int mark = 0; mark < code.length(); mark++) {
                if (mark > 0) signal.silence(dit);
                signal.tone(code.charAt(mark) == '-' ? 3 * dit : dit);
            }
        }
        signal.silence(2300);
        signal.finish();
        return decoder.getText().trim();
    }

    private static final class StereoSignal {
        private final CwDecoder decoder;
        private final int channel;
        private final short[] pending = new short[FRAME * 2];
        private int used;
        private double targetPhase, interferencePhase;
        StereoSignal(CwDecoder decoder, int channel) { this.decoder = decoder; this.channel = channel; }
        void tone(int ms) { emit(ms, true); }
        void silence(int ms) { emit(ms, false); }
        private void emit(int ms, boolean on) {
            int samples = (int)Math.round(RATE * ms / 1000.0);
            for (int i = 0; i < samples; i++) {
                double target = on ? 7000 * Math.sin(targetPhase) : 0;
                // Put a strong unrelated carrier on the unselected channel to
                // verify that left/right selection does not decode cross-talk.
                double interference = (channel == 1 || channel == 2)
                        ? 12000 * Math.sin(interferencePhase) : target;
                double left = channel == 2 ? interference : target;
                double right = channel == 1 ? interference : target;
                pending[used++] = (short)Math.round(left);
                pending[used++] = (short)Math.round(right);
                targetPhase += 2 * Math.PI * 700 / RATE;
                interferencePhase += 2 * Math.PI * 1100 / RATE;
                if (used == pending.length) flush();
            }
        }
        void finish() {
            if (used > 0) {
                while (used < pending.length) pending[used++] = 0;
                flush();
            }
        }
        private void flush() {
            decoder.process(pending.clone(), FRAME, channel, RATE);
            used = 0;
        }
    }

    private static String decode(String message, int wpm, int noise) {
        return decode(message, wpm, noise, 700);
    }

    private static String decode(String message, int wpm, int noise, int toneHz) {
        CwDecoder decoder = new CwDecoder();
        Signal signal = new Signal(decoder, noise, toneHz);
        int dit = (int)Math.round(1200.0 / wpm);
        String[] words = message.split(" ", -1);
        for (int word = 0; word < words.length; word++) {
            if (word > 0) signal.silence(7 * dit);
            String value = words[word];
            for (int c = 0; c < value.length(); c++) {
                if (c > 0) signal.silence(3 * dit);
                String code = CODES[CHARS.indexOf(value.charAt(c))];
                for (int mark = 0; mark < code.length(); mark++) {
                    if (mark > 0) signal.silence(dit);
                    signal.tone((code.charAt(mark) == '-') ? 3 * dit : dit);
                }
            }
        }
        signal.silence(2300);
        signal.finish();
        System.out.println("CW_DETAIL wpm=" + wpm + " " + decoder.getDebug());
        return decoder.getText().trim();
    }

    private static final class Signal {
        private final CwDecoder decoder;
        private final Random random = new Random(23);
        private final int noise;
        private final int toneHz;
        private final short[] pending = new short[FRAME];
        private int used;
        private double phase;
        Signal(CwDecoder decoder, int noise, int toneHz) { this.decoder = decoder; this.noise = noise; this.toneHz = toneHz; }
        void tone(int ms) { emit(ms, true); }
        void silence(int ms) { emit(ms, false); }
        void toneWithBriefDropout(int ms) {
            int first = Math.max(10, ms / 2);
            emit(first, true);
            emit(10, false);
            emit(Math.max(0, ms - first - 10), true);
        }
        void toneWithDropout(int ms, int dropoutMs) {
            int first = Math.max(10, ms / 2);
            emit(first, true);
            emit(dropoutMs, false);
            emit(Math.max(0, ms - first - dropoutMs), true);
        }
        void toneAtFrequency(int ms, int frequencyHz) {
            int samples = (int)Math.round(RATE * ms / 1000.0);
            for (int i = 0; i < samples; i++) {
                double value = 7000 * Math.sin(phase);
                pending[used++] = (short)Math.round(value + noise * random.nextGaussian());
                phase += 2 * Math.PI * frequencyHz / RATE;
                if (used == FRAME) flush();
            }
        }
        private void emit(int ms, boolean on) {
            int samples = (int)Math.round(RATE * ms / 1000.0);
            for (int i = 0; i < samples; i++) {
                double value = (on ? 7000 * Math.sin(phase) : 0) + noise * random.nextGaussian();
                pending[used++] = (short)Math.max(-32768, Math.min(32767, Math.round(value)));
                phase += 2 * Math.PI * toneHz / RATE;
                if (used == FRAME) flush();
            }
        }
        void finish() {
            if (used > 0) {
                while (used < FRAME) pending[used++] = 0;
                flush();
            }
        }
        private void flush() {
            decoder.process(pending.clone(), FRAME, 0, RATE);
            used = 0;
        }
    }
}
