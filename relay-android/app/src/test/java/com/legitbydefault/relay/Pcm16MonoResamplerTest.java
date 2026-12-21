package com.legitbydefault.relay;

import static org.junit.Assert.*;
import java.util.Arrays;
import org.junit.Test;

public class Pcm16MonoResamplerTest {
    @Test public void converts48kTo16kWithExpectedSampleCount() {
        Pcm16MonoResampler converter = new Pcm16MonoResampler(48000, 16000);
        short[] input = new short[4800];
        Arrays.fill(input, (short) 12000);
        short[] output = converter.process(input, input.length);
        assertEquals(1600, output.length);
        for (short sample : output) assertEquals(12000, sample);
    }

    @Test public void preservesConversionPhaseAcrossCallbackBoundaries() {
        short[] input = new short[4410];
        for (int i = 0; i < input.length; i++) input[i] = (short) (i % 2000);
        Pcm16MonoResampler wholeConverter = new Pcm16MonoResampler(44100, 16000);
        short[] whole = wholeConverter.process(input, input.length);

        Pcm16MonoResampler chunkedConverter = new Pcm16MonoResampler(44100, 16000);
        short[] a = chunkedConverter.process(Arrays.copyOfRange(input, 0, 137), 137);
        short[] b = chunkedConverter.process(Arrays.copyOfRange(input, 137, 2901), 2764);
        short[] c = chunkedConverter.process(Arrays.copyOfRange(input, 2901, input.length),
                input.length - 2901);
        short[] chunked = new short[a.length + b.length + c.length];
        System.arraycopy(a, 0, chunked, 0, a.length);
        System.arraycopy(b, 0, chunked, a.length, b.length);
        System.arraycopy(c, 0, chunked, a.length + b.length, c.length);
        assertArrayEquals(whole, chunked);
        assertEquals(1600, chunked.length);
    }

    @Test public void resetDiscardsPartialSampleFromPreviousAudioSegment() {
        Pcm16MonoResampler reused = new Pcm16MonoResampler(44100, 16000);
        reused.process(new short[] {30000}, 1);
        reused.reset();

        short[] nextSegment = new short[] {1000, 2000, 3000, 4000, 5000, 6000};
        Pcm16MonoResampler fresh = new Pcm16MonoResampler(44100, 16000);
        assertArrayEquals(fresh.process(nextSegment, nextSegment.length),
                reused.process(nextSegment, nextSegment.length));
    }

    @Test public void downsamplingAveragesInputSamplesAndDoesNotClip() {
        Pcm16MonoResampler converter = new Pcm16MonoResampler(48000, 16000);
        short[] output = converter.process(new short[] {30000, 30000, -30000}, 3);
        assertEquals(1, output.length);
        assertEquals(10000, output[0]);
    }


    @Test public void supportsUpsamplingForNarrowbandInput() {
        Pcm16MonoResampler converter = new Pcm16MonoResampler(8000, 16000);
        short[] input = new short[] {1000, -2000, 3000, -4000};
        short[] output = converter.process(input, input.length);
        assertEquals(8, output.length);
        assertArrayEquals(new short[] {1000, 1000, -2000, -2000,
                3000, 3000, -4000, -4000}, output);
    }

    @Test public void emptyChunkDoesNotAdvanceConversionState() {
        Pcm16MonoResampler converter = new Pcm16MonoResampler(44100, 16000);
        assertEquals(0, converter.process(new short[0], 0).length);
        short[] output = converter.process(new short[441], 441);
        assertEquals(160, output.length);
    }

    @Test public void rejectsInvalidRatesAndLengths() {
        try {
            new Pcm16MonoResampler(0, 16000);
            fail("Expected invalid sample rate");
        } catch (IllegalArgumentException expected) { }
        Pcm16MonoResampler converter = new Pcm16MonoResampler(48000, 16000);
        try {
            converter.process(new short[2], 3);
            fail("Expected invalid input length");
        } catch (IllegalArgumentException expected) { }
    }
}
