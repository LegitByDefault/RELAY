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
        short[] actual = new short[2];
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(actual);
        assertArrayEquals(new short[] {2000, 0}, actual);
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
        short[] output = new short[1600];
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(output);
        for (short sample : output) assertEquals(6000, sample);
    }

    @Test public void rejectsIncompleteStereoFrame() {
        SpeechAudioBridge bridge = new SpeechAudioBridge(48000, 2, 16000);
        try {
            bridge.process(new short[] {1, 2, 3}, 3);
            fail("Expected incomplete frame rejection");
        } catch (IllegalArgumentException expected) { }
    }
}
