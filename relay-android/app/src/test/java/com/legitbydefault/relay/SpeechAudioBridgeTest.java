package com.legitbydefault.relay;

import static org.junit.Assert.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.junit.Test;

public class SpeechAudioBridgeTest {
    @Test public void convertsMonoToLittleEndianPcm16AtTargetRate() {
        SpeechAudioBridge bridge = new SpeechAudioBridge(16000, 1, 16000);
        byte[] bytes = bridge.process(new short[] {0x1234, -2}, 2);
        assertArrayEquals(new byte[] {0x34, 0x12, (byte) 0xfe, (byte) 0xff}, bytes);
    }

    @Test public void downmixesStereoBeforeResampling() {
        SpeechAudioBridge bridge = new SpeechAudioBridge(16000, 2, 16000);
        byte[] bytes = bridge.process(new short[] {1000, 3000, -2000, 2000}, 4);
        short[] actual = decode(bytes);
        assertArrayEquals(new short[] {2000, 0}, actual);
    }

    @Test public void selectsLeftStereoChannelWhenConfigured() {
        SpeechAudioBridge bridge = new SpeechAudioBridge(16000, 2, 16000, 1);
        byte[] bytes = bridge.process(new short[] {1200, -9000, -3400, 7000}, 4);
        assertArrayEquals(new short[] {1200, -3400}, decode(bytes));
    }

    @Test public void selectsRightStereoChannelWhenConfigured() {
        SpeechAudioBridge bridge = new SpeechAudioBridge(16000, 2, 16000, 2);
        byte[] bytes = bridge.process(new short[] {1200, -9000, -3400, 7000}, 4);
        assertArrayEquals(new short[] {-9000, 7000}, decode(bytes));
    }

    @Test public void summationSelectionUsesClippingSafeStereoDownmix() {
        SpeechAudioBridge bridge = new SpeechAudioBridge(16000, 2, 16000, 3);
        byte[] bytes = bridge.process(new short[] {30000, 30000, -30000, 30000}, 4);
        assertArrayEquals(new short[] {30000, 0}, decode(bytes));
    }

    @Test public void converts44100StereoFramesTo16000MonoFrames() {
        SpeechAudioBridge bridge = new SpeechAudioBridge(44100, 2, 16000);
        short[] stereo = new short[4410 * 2];
        for (int i = 0; i < 4410; i++) {
            stereo[i * 2] = 6000;
            stereo[i * 2 + 1] = 6000;
        }
        byte[] bytes = bridge.process(stereo, stereo.length);
        assertEquals(1600 * 2, bytes.length);
        short[] output = decode(bytes);
        assertEquals(1600, output.length);
        for (short sample : output) assertEquals(6000, sample);
    }

    @Test public void resamplingIsInvariantToAudioRecordCallbackBoundaries() {
        short[] input = new short[4410];
        for (int i = 0; i < input.length; i++) {
            input[i] = (short) ((i * 7919) % 60001 - 30000);
        }

        SpeechAudioBridge wholeBridge = new SpeechAudioBridge(44100, 1, 16000);
        byte[] whole = wholeBridge.process(input, input.length);

        SpeechAudioBridge chunkedBridge = new SpeechAudioBridge(44100, 1, 16000);
        java.io.ByteArrayOutputStream chunked = new java.io.ByteArrayOutputStream();
        int offset = 0;
        int[] callbackSizes = {1, 7, 113, 29, 512, 3, 997, 64};
        int callback = 0;
        while (offset < input.length) {
            int count = Math.min(callbackSizes[callback++ % callbackSizes.length],
                    input.length - offset);
            byte[] converted = chunkedBridge.process(inputSlice(input, offset, count), count);
            chunked.write(converted, 0, converted.length);
            offset += count;
        }

        assertArrayEquals(whole, chunked.toByteArray());
    }

    private static short[] inputSlice(short[] input, int offset, int count) {
        short[] slice = new short[count];
        System.arraycopy(input, offset, slice, 0, count);
        return slice;
    }

    @Test public void resetDoesNotBlendSamplesAcrossInputRoutes() {
        SpeechAudioBridge reused = new SpeechAudioBridge(44100, 1, 16000);
        assertEquals(0, reused.process(new short[] {30000}, 1).length);
        reused.reset();

        short[] nextInput = new short[] {1000, 2000, 3000, 4000, 5000, 6000};
        SpeechAudioBridge fresh = new SpeechAudioBridge(44100, 1, 16000);
        assertArrayEquals(decode(fresh.process(nextInput, nextInput.length)),
                decode(reused.process(nextInput, nextInput.length)));
    }

    @Test public void rejectsIncompleteStereoFrame() {
        SpeechAudioBridge bridge = new SpeechAudioBridge(48000, 2, 16000);
        try {
            bridge.process(new short[] {1, 2, 3}, 3);
            fail("Expected incomplete frame rejection");
        } catch (IllegalArgumentException expected) { }
    }

    @Test public void rejectsAnalyticAndInvalidChannelSelections() {
        try {
            new SpeechAudioBridge(48000, 2, 16000, 4);
            fail("Analytic input cannot be converted to speech audio");
        } catch (IllegalArgumentException expected) { }
        try {
            new SpeechAudioBridge(48000, 1, 16000, 1);
            fail("A mono input has no independently selectable channel");
        } catch (IllegalArgumentException expected) { }
    }

    private static short[] decode(byte[] bytes) {
        short[] samples = new short[bytes.length / 2];
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(samples);
        return samples;
    }
}
