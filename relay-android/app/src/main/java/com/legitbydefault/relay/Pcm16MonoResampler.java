package com.legitbydefault.relay;

import java.util.Arrays;

/**
 * Stateful PCM16 mono sample-rate converter for streaming speech engines.
 *
 * Uses a box-average low-pass resampler. State is retained across AudioRecord
 * callbacks so callback boundaries do not reset the conversion phase.
 */
final class Pcm16MonoResampler {
    private final int inputRate;
    private final int outputRate;
    private final double inputSamplesPerOutput;
    private double outputWidthRemaining;
    private double weightedSum;

    Pcm16MonoResampler(int inputRate, int outputRate) {
        if (inputRate <= 0 || outputRate <= 0)
            throw new IllegalArgumentException("Sample rates must be positive");
        this.inputRate = inputRate;
        this.outputRate = outputRate;
        this.inputSamplesPerOutput = inputRate / (double) outputRate;
        this.outputWidthRemaining = inputSamplesPerOutput;
    }

    /**
     * Converts the next mono PCM16 chunk. The returned array may be empty when
     * the input chunk does not yet complete an output sample interval.
     */
    short[] process(short[] input, int length) {
        if (input == null) throw new IllegalArgumentException("Input is required");
        if (length < 0 || length > input.length)
            throw new IllegalArgumentException("Invalid input length");
        if (length == 0) return new short[0];

        int capacity = (int) Math.ceil(length * (double) outputRate / inputRate) + 2;
        short[] output = new short[capacity];
        int outputCount = 0;

        for (int i = 0; i < length; i++) {
            double inputRemaining = 1.0;
            double sample = input[i];
            while (inputRemaining > 1.0e-12) {
                double portion = Math.min(inputRemaining, outputWidthRemaining);
                weightedSum += sample * portion;
                inputRemaining -= portion;
                outputWidthRemaining -= portion;

                if (outputWidthRemaining <= 1.0e-10) {
                    long rounded = Math.round(weightedSum / inputSamplesPerOutput);
                    if (rounded > Short.MAX_VALUE) rounded = Short.MAX_VALUE;
                    if (rounded < Short.MIN_VALUE) rounded = Short.MIN_VALUE;
                    if (outputCount == output.length)
                        output = Arrays.copyOf(output, output.length + 8);
                    output[outputCount++] = (short) rounded;
                    weightedSum = 0.0;
                    outputWidthRemaining = inputSamplesPerOutput;
                }
            }
        }
        return Arrays.copyOf(output, outputCount);
    }

    /** Discards partial-sample state at a discontinuous input boundary. */
    void reset() {
        outputWidthRemaining = inputSamplesPerOutput;
        weightedSum = 0.0;
    }

    int getInputRate() { return inputRate; }
    int getOutputRate() { return outputRate; }
}
