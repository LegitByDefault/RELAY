package com.legitbydefault.relay;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Converts RELAY AudioRecord chunks into the mono, little-endian PCM16 stream
 * expected by offline speech recognizers. This class does not own the
 * microphone and is intended to be fed from the existing AudioRecord callback.
 */
final class SpeechAudioBridge {
    private final Pcm16MonoResampler resampler;
    private final int inputChannels;
    private final int channelSelect;

    SpeechAudioBridge(int inputRate, int inputChannels, int outputRate) {
        this(inputRate, inputChannels, outputRate, 0);
    }

    /**
     * @param channelSelect RELAY input selection: 0/default or 3/summation
     *                      downmix stereo; 1 selects left; 2 selects right.
     *                      Analytic channel 4 is intentionally unsupported.
     */
    SpeechAudioBridge(int inputRate, int inputChannels, int outputRate, int channelSelect) {
        if (inputChannels != 1 && inputChannels != 2)
            throw new IllegalArgumentException("Only mono and stereo input are supported");
        if (channelSelect < 0 || channelSelect > 3)
            throw new IllegalArgumentException("Unsupported input channel selection");
        if (inputChannels == 1 && channelSelect != 0)
            throw new IllegalArgumentException("Channel selection requires stereo input");
        this.inputChannels = inputChannels;
        this.channelSelect = channelSelect;
        this.resampler = new Pcm16MonoResampler(inputRate, outputRate);
    }

    /** Clears partial resampler state before audio from a different source/segment. */
    void reset() {
        resampler.reset();
    }

    /**
     * @param interleavedInput mono samples or interleaved L/R stereo samples
     * @param sampleCount number of shorts, not frames
     * @return little-endian mono PCM16 bytes; may be empty for a partial interval
     */
    byte[] process(short[] interleavedInput, int sampleCount) {
        if (interleavedInput == null)
            throw new IllegalArgumentException("Input is required");
        if (sampleCount < 0 || sampleCount > interleavedInput.length)
            throw new IllegalArgumentException("Invalid sample count");
        if (sampleCount % inputChannels != 0)
            throw new IllegalArgumentException("Incomplete audio frame");

        int frames = sampleCount / inputChannels;
        if (frames == 0) return new byte[0];

        short[] mono;
        if (inputChannels == 1) {
            mono = new short[frames];
            System.arraycopy(interleavedInput, 0, mono, 0, frames);
        } else {
            mono = new short[frames];
            for (int i = 0; i < frames; i++) {
                int left = interleavedInput[i * 2];
                int right = interleavedInput[i * 2 + 1];
                if (channelSelect == 1) {
                    mono[i] = (short) left;
                } else if (channelSelect == 2) {
                    mono[i] = (short) right;
                } else {
                    // Average rather than add at full scale to avoid clipping.
                    mono[i] = (short) ((left + right) / 2);
                }
            }
        }

        short[] converted = resampler.process(mono, mono.length);
        ByteBuffer bytes = ByteBuffer.allocate(converted.length * 2)
                .order(ByteOrder.LITTLE_ENDIAN);
        for (short sample : converted) bytes.putShort(sample);
        return bytes.array();
    }
}
