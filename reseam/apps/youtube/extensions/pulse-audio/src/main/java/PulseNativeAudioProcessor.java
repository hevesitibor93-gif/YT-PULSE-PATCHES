import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import android.util.Log;
import app.ytpulse.settings.PulseSettings;
import app.ytpulse.extension.PulseNativeDiagnostics;
import app.ytpulse.extension.PulseNativeProfile;

/**
 * PULSE Native PCM processor.
 *
 * bnr is Media3 BaseAudioProcessor in YouTube 20.05.46.
 * Extend it so Media3 owns the pending-format, output-buffer and EOS lifecycle.
 */
public final class PulseNativeAudioProcessor extends bnr {
    private static final float[] FREQUENCIES = {
        31.5f, 63f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f
    };
    private static final float SUB_BASS_FREQUENCY = 38f;
    private static final float EQ_SMOOTHING = 0.22f;
    // Media3 keeps the pending configuration separate until flush().
    private int pendingSampleRate;
    private int pendingChannelCount;
    private int pendingEncoding;
    private int sampleRate;
    private int channelCount;
    private int encoding;
    private Biquad[][] eqFilters = new Biquad[0][];
    private Biquad[] subFilters = new Biquad[0];
    private Biquad[] vocalPresenceFilters = new Biquad[0];
    private Biquad[] sibilanceControlFilters = new Biquad[0];
    private Biquad[] airShelfFilters = new Biquad[0];
    private final float[] currentEq = new float[10];
    private float currentSubBass;
    private float[][] reverbDelayA = new float[0][];
    private float[][] reverbDelayB = new float[0][];
    private float[][] reverbDelayC = new float[0][];
    private float[][] reverbDelayD = new float[0][];
    private int[] reverbIndexA = new int[0];
    private int[] reverbIndexB = new int[0];
    private int[] reverbIndexC = new int[0];
    private int[] reverbIndexD = new int[0];
    private float currentOutputGain = 1.0f;
    private boolean wasNativeActive;
    // Reuse the DSP working array; output ByteBuffers are transferred to Media3 and cannot be reused safely.
    private float[] processingSamples = new float[0];
    private static volatile boolean loggedPcm;
    private static final String TAG = "YTPULSE_NATIVE";

    /** BaseAudioProcessor hook: validate and stage the incoming PCM format. */
    @Override
    protected bno j(bno format) {
        if (format == null || format.b < 8000 || format.c < 1 || format.c > 8
                || (format.d != 2 && format.d != 4)) {
            pendingSampleRate = 0;
            pendingChannelCount = 0;
            pendingEncoding = 0;
            PulseNativeDiagnostics.rejectedFormat(
                format == null ? "null format" : "unsupported format");
            return bno.a;
        }

        pendingSampleRate = format.b;
        pendingChannelCount = format.c;
        pendingEncoding = format.d;
        PulseNativeDiagnostics.acceptedFormat(format.b, format.c, format.d);
        Log.i(TAG, "FORMAT staged: rate=" + format.b
            + " channels=" + format.c + " encoding=" + format.d);
        return format;
    }

    /** AudioProcessor.queueInput. BaseAudioProcessor supplies getOutput/EOS semantics. */
    @Override
    public void f(ByteBuffer input) {
        if (input == null || !input.hasRemaining() || !isConfiguredActive()) return;

        final ByteBuffer original = input.duplicate();
        final int bytesPerSample = encoding == 2 ? 2 : 4;
        final int frameSize = bytesPerSample * channelCount;
        final int byteCount = input.remaining();
        final int frames = byteCount / frameSize;
        final ByteBuffer outputBuffer = k(byteCount).order(ByteOrder.nativeOrder());

        final boolean nativeActive;
        try {
            nativeActive = PulseSettings.engineEnabled.getValue()
                && PulseSettings.nativeEngineEnabled.getValue()
                && PulseNativeProfile.isNativeReady();
        } catch (Throwable ignored) {
            outputBuffer.put(input);
            outputBuffer.flip();
            return;
        }

        PulseNativeDiagnostics.pcmReceived(byteCount, frames, nativeActive);
        if (!loggedPcm) {
            Log.i(TAG, "PCM received: bytes=" + byteCount + " frames="
                + frames + " nativeActive=" + nativeActive);
            loggedPcm = true;
        }

        if (!nativeActive) {
            wasNativeActive = false;
            outputBuffer.put(input);
            outputBuffer.flip();
            return;
        }

        try {
            PulseNativeAudioProcessor.ensureNativeProfileInitialized();
            updateFilters();

            if (!wasNativeActive) {
                resetFilterState();
                wasNativeActive = true;
                Log.i(TAG, "DSP active: SUB=" + PulseSettings.subBassDb.getValue());
            }

            // Process the complete PCM block first so a transparent peak guard can
            // preserve the waveform instead of soft-clipping individual samples.
            final int requiredSamples = frames * channelCount;
            if (processingSamples.length < requiredSamples) {
                processingSamples = new float[requiredSamples];
            }
            float[] processedSamples = processingSamples;
            int sampleIndex = 0;
            final float stereoWidth = Math.max(0.0f, Math.min(2.0f,
                PulseSettings.nativeStereoWidth.getValue().floatValue() / 100.0f));
            final boolean reverbOn = PulseSettings.nativeReverbEnabled.getValue();
            final float reverbMix = Math.max(0.0f, Math.min(0.40f,
                PulseSettings.nativeReverbMix.getValue().floatValue() / 100.0f));
            final float reverbRoom = Math.max(0.10f, Math.min(1.0f,
                PulseSettings.nativeReverbRoom.getValue().floatValue() / 100.0f));
            final float reverbFeedback = 0.35f + reverbRoom * 0.38f;
            for (int frame = 0; frame < frames; frame++) {
                for (int channel = 0; channel < channelCount; channel++) {
                    float sample = encoding == 2
                        ? input.getShort() / 32768.0f
                        : input.getFloat();

                    float processed = sample;
                    for (int band = 0; band < 10; band++) {
                        processed = eqFilters[channel][band].process(processed);
                    }

                    processed = vocalPresenceFilters[channel].process(processed);
                    processed = sibilanceControlFilters[channel].process(processed);
                    processed = airShelfFilters[channel].process(processed);
                    processed = subFilters[channel].process(processed);
                    processedSamples[sampleIndex++] = processed;
                }
                // Mid/side stereo width. Mono and multichannel streams remain untouched.
                if (channelCount == 2) {
                    float left = processedSamples[sampleIndex - 2];
                    float right = processedSamples[sampleIndex - 1];
                    float mid = (left + right) * 0.5f;
                    float side = (left - right) * 0.5f;
                    left = mid + side * stereoWidth;
                    right = mid - side * stereoWidth;
                    processedSamples[sampleIndex - 2] = left;
                    processedSamples[sampleIndex - 1] = right;
                }
                if (reverbOn) {
                    for (int channel = 0; channel < channelCount; channel++) {
                        int index = sampleIndex - channelCount + channel;
                        float dry = processedSamples[index];
                        float a = reverbDelayA[channel][reverbIndexA[channel]];
                        float b = reverbDelayB[channel][reverbIndexB[channel]];
                        float c = reverbDelayC[channel][reverbIndexC[channel]];
                        float d = reverbDelayD[channel][reverbIndexD[channel]];
                        reverbDelayA[channel][reverbIndexA[channel]] = dry + a * reverbFeedback;
                        reverbDelayB[channel][reverbIndexB[channel]] = dry + b * (reverbFeedback * 0.97f);
                        reverbDelayC[channel][reverbIndexC[channel]] = dry + c * (reverbFeedback * 0.93f);
                        reverbDelayD[channel][reverbIndexD[channel]] = dry + d * (reverbFeedback * 0.89f);
                        reverbIndexA[channel] = (reverbIndexA[channel] + 1) % reverbDelayA[channel].length;
                        reverbIndexB[channel] = (reverbIndexB[channel] + 1) % reverbDelayB[channel].length;
                        reverbIndexC[channel] = (reverbIndexC[channel] + 1) % reverbDelayC[channel].length;
                        reverbIndexD[channel] = (reverbIndexD[channel] + 1) % reverbDelayD[channel].length;
                        processedSamples[index] = dry * (1.0f - reverbMix)
                            + (a + b + c + d) * (0.125f * reverbMix);
                    }
                }
            }

            float outputGainDb = Math.max(-12.0f, Math.min(12.0f,
                PulseSettings.outputGainDb.getValue().floatValue()));
            // Manual gain only: no automatic block-level gain reduction.
            currentOutputGain = (float) Math.pow(10.0, outputGainDb / 20.0);

            // The reusable array may be larger than this PCM block. Write only
            // the samples produced by the current input, never stale tail data.
            for (int i = 0; i < requiredSamples; i++) {
                float processed = processedSamples[i] * currentOutputGain;
                if (encoding == 2) {
                    int pcm = Math.round(processed * 32767.0f);
                    pcm = Math.max(-32768, Math.min(32767, pcm));
                    outputBuffer.putShort((short) pcm);
                } else {
                    outputBuffer.putFloat(Math.max(-1.0f, Math.min(1.0f, processed)));
                }
            }

            while (input.hasRemaining()) outputBuffer.put(input.get());
        } catch (Throwable error) {
            PulseNativeDiagnostics.error(error.toString());
            Log.e(TAG, "DSP processing failed; passing audio through", error);
            outputBuffer.clear();
            outputBuffer.put(original);
            input.position(input.limit());
        }
        outputBuffer.flip();
    }

    /** BaseAudioProcessor hook called after Media3 flushes a new format into service. */
    @Override
    protected void l() {
        sampleRate = pendingSampleRate;
        channelCount = pendingChannelCount;
        encoding = pendingEncoding;
        eqFilters = new Biquad[channelCount > 0 ? channelCount : 0][10];
        subFilters = new Biquad[channelCount > 0 ? channelCount : 0];
        vocalPresenceFilters = new Biquad[channelCount > 0 ? channelCount : 0];
        sibilanceControlFilters = new Biquad[channelCount > 0 ? channelCount : 0];
        airShelfFilters = new Biquad[channelCount > 0 ? channelCount : 0];
        reverbDelayA = new float[channelCount > 0 ? channelCount : 0][];
        reverbDelayB = new float[channelCount > 0 ? channelCount : 0][];
        reverbDelayC = new float[channelCount > 0 ? channelCount : 0][];
        reverbDelayD = new float[channelCount > 0 ? channelCount : 0][];
        reverbIndexA = new int[channelCount > 0 ? channelCount : 0];
        reverbIndexB = new int[channelCount > 0 ? channelCount : 0];
        reverbIndexC = new int[channelCount > 0 ? channelCount : 0];
        reverbIndexD = new int[channelCount > 0 ? channelCount : 0];
        for (int channel = 0; channel < channelCount; channel++) {
            for (int band = 0; band < 10; band++) {
                eqFilters[channel][band] = new Biquad();
            }
            subFilters[channel] = new Biquad();
            vocalPresenceFilters[channel] = new Biquad();
            vocalPresenceFilters[channel].setPeaking(sampleRate, 3200f, 0.85f, 0.8f);
            sibilanceControlFilters[channel] = new Biquad();
            sibilanceControlFilters[channel].setPeaking(sampleRate, 6400f, 2.0f, -1.0f);
            airShelfFilters[channel] = new Biquad();
            airShelfFilters[channel].setHighShelf(sampleRate, 10000f, 1.0f);
            reverbDelayA[channel] = new float[Math.max(1, sampleRate * 29 / 1000)];
            reverbDelayB[channel] = new float[Math.max(1, sampleRate * 37 / 1000)];
            reverbDelayC[channel] = new float[Math.max(1, sampleRate * 41 / 1000)];
            reverbDelayD[channel] = new float[Math.max(1, sampleRate * 43 / 1000)];
        }
        resetFilterState();
        wasNativeActive = false;
    }

    /** BaseAudioProcessor hook called by Media3 reset(). */
    @Override
    protected void m() {
        pendingSampleRate = 0;
        pendingChannelCount = 0;
        pendingEncoding = 0;
        clearFormat();
        for (int i = 0; i < currentEq.length; i++) currentEq[i] = 0f;
        currentSubBass = 0f;
        currentOutputGain = 1.0f;
        wasNativeActive = false;
        loggedPcm = false;
        processingSamples = new float[0];
    }

    /** BaseAudioProcessor owns the end-of-stream state and drain semantics. */
    @Override
    protected void n() {
        // No delayed samples are generated by the PULSE processor.
    }

    private boolean isConfiguredActive() {
        return sampleRate > 0 && channelCount > 0
            && (encoding == 2 || encoding == 4);
    }

    public static synchronized void ensureNativeProfileInitialized() {
        PulseNativeProfile.ensureInitialized();
    }

    private void updateFilters() {
        float[] targets = readNativeEq();
        float targetSub = Math.max(0f, Math.min(24f,
            PulseSettings.subBassDb.getValue().floatValue()));

        for (int band = 0; band < 10; band++) {
            currentEq[band] += (targets[band] - currentEq[band]) * EQ_SMOOTHING;
        }
        currentSubBass += (targetSub - currentSubBass) * EQ_SMOOTHING;

        for (int channel = 0; channel < channelCount; channel++) {
            for (int band = 0; band < 10; band++) {
                eqFilters[channel][band].setPeaking(
                    sampleRate, FREQUENCIES[band], 1.0f, currentEq[band]
                );
            }
            subFilters[channel].setLowShelf(
                sampleRate, SUB_BASS_FREQUENCY, currentSubBass
            );
        }
    }

    private static float[] readNativeEq() {
        return new float[] {
            PulseSettings.nativeEq31.getValue().floatValue(),
            PulseSettings.nativeEq63.getValue().floatValue(),
            PulseSettings.nativeEq125.getValue().floatValue(),
            PulseSettings.nativeEq250.getValue().floatValue(),
            PulseSettings.nativeEq500.getValue().floatValue(),
            PulseSettings.nativeEq1k.getValue().floatValue(),
            PulseSettings.nativeEq2k.getValue().floatValue(),
            PulseSettings.nativeEq4k.getValue().floatValue(),
            PulseSettings.nativeEq8k.getValue().floatValue(),
            PulseSettings.nativeEq16k.getValue().floatValue()
        };
    }

    private void clearFormat() {
        sampleRate = 0;
        channelCount = 0;
        encoding = 0;
        eqFilters = new Biquad[0][];
        subFilters = new Biquad[0];
        vocalPresenceFilters = new Biquad[0];
        sibilanceControlFilters = new Biquad[0];
        airShelfFilters = new Biquad[0];
        reverbDelayA = new float[0][];
        reverbDelayB = new float[0][];
        reverbDelayC = new float[0][];
        reverbDelayD = new float[0][];
        reverbIndexA = new int[0];
        reverbIndexB = new int[0];
        reverbIndexC = new int[0];
        reverbIndexD = new int[0];
        wasNativeActive = false;
    }

    private void resetFilterState() {
        for (Biquad[] channel : eqFilters) {
            for (Biquad filter : channel) filter.reset();
        }
        for (Biquad filter : subFilters) filter.reset();
        for (Biquad filter : vocalPresenceFilters) filter.reset();
        for (Biquad filter : sibilanceControlFilters) filter.reset();
        for (Biquad filter : airShelfFilters) filter.reset();
        for (int channel = 0; channel < reverbDelayA.length; channel++) {
            java.util.Arrays.fill(reverbDelayA[channel], 0f);
            java.util.Arrays.fill(reverbDelayB[channel], 0f);
            java.util.Arrays.fill(reverbDelayC[channel], 0f);
            java.util.Arrays.fill(reverbDelayD[channel], 0f);
            reverbIndexA[channel] = 0;
            reverbIndexB[channel] = 0;
            reverbIndexC[channel] = 0;
            reverbIndexD[channel] = 0;
        }
    }

    private static float softClipOutput(float value) {
        float magnitude = Math.abs(value);
        if (magnitude <= 0.97f) return value;
        float limited = 0.97f + 0.029f
            * (float) Math.tanh((magnitude - 0.97f) / 0.029f);
        return Math.copySign(Math.min(0.999f, limited), value);
    }

    private static final class Biquad {
        private double b0 = 1.0;
        private double b1;
        private double b2;
        private double a1;
        private double a2;
        private double z1;
        private double z2;

        void setPeaking(int rate, float frequency, float q, float gainDb) {
            if (Math.abs(gainDb) < 0.001f || frequency >= rate * 0.49f) {
                identity();
                return;
            }
            double a = Math.pow(10.0, gainDb / 40.0);
            double w0 = 2.0 * Math.PI * frequency / rate;
            double cos = Math.cos(w0);
            double alpha = Math.sin(w0) / (2.0 * q);
            double a0 = 1.0 + alpha / a;
            b0 = (1.0 + alpha * a) / a0;
            b1 = (-2.0 * cos) / a0;
            b2 = (1.0 - alpha * a) / a0;
            a1 = (-2.0 * cos) / a0;
            a2 = (1.0 - alpha / a) / a0;
        }

        void setHighPass(int rate, float frequency, float q) {
            if (frequency >= rate * 0.49f) { identity(); return; }
            double w0 = 2.0 * Math.PI * frequency / rate;
            double cos = Math.cos(w0);
            double alpha = Math.sin(w0) / (2.0 * q);
            double a0 = 1.0 + alpha;
            b0 = ((1.0 + cos) * 0.5) / a0;
            b1 = -(1.0 + cos) / a0;
            b2 = ((1.0 + cos) * 0.5) / a0;
            a1 = (-2.0 * cos) / a0;
            a2 = (1.0 - alpha) / a0;
        }

        void setHighShelf(int rate, float frequency, float gainDb) {
            if (Math.abs(gainDb) < 0.001f || frequency >= rate * 0.49f) { identity(); return; }
            double a = Math.pow(10.0, gainDb / 40.0);
            double w0 = 2.0 * Math.PI * frequency / rate;
            double cos = Math.cos(w0), sin = Math.sin(w0);
            double alpha = sin * 0.5 * Math.sqrt(2.0);
            double beta = 2.0 * Math.sqrt(a) * alpha;
            double a0 = (a + 1.0) - (a - 1.0) * cos + beta;
            b0 = a * ((a + 1.0) + (a - 1.0) * cos + beta) / a0;
            b1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cos) / a0;
            b2 = a * ((a + 1.0) + (a - 1.0) * cos - beta) / a0;
            a1 = 2.0 * ((a - 1.0) - (a + 1.0) * cos) / a0;
            a2 = ((a + 1.0) - (a - 1.0) * cos - beta) / a0;
        }

        void setLowShelf(int rate, float frequency, float gainDb) {
            if (Math.abs(gainDb) < 0.001f || frequency >= rate * 0.49f) {
                identity();
                return;
            }
            double a = Math.pow(10.0, gainDb / 40.0);
            double w0 = 2.0 * Math.PI * frequency / rate;
            double cos = Math.cos(w0);
            double sin = Math.sin(w0);
            double alpha = sin * 0.5 * Math.sqrt(2.0);
            double beta = 2.0 * Math.sqrt(a) * alpha;
            double a0 = (a + 1.0) + (a - 1.0) * cos + beta;
            b0 = a * ((a + 1.0) - (a - 1.0) * cos + beta) / a0;
            b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cos) / a0;
            b2 = a * ((a + 1.0) - (a - 1.0) * cos - beta) / a0;
            a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cos) / a0;
            a2 = ((a + 1.0) + (a - 1.0) * cos - beta) / a0;
        }

        float process(float input) {
            double output = b0 * input + z1;
            z1 = b1 * input - a1 * output + z2;
            z2 = b2 * input - a2 * output;
            if (!Double.isFinite(output)) {
                reset();
                return input;
            }
            return (float) output;
        }

        void reset() {
            z1 = 0.0;
            z2 = 0.0;
        }

        private void identity() {
            b0 = 1.0;
            b1 = b2 = a1 = a2 = 0.0;
            reset();
        }
    }
}
