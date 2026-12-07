import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import android.util.Log;
import app.ytpulse.settings.PulseSettings;

/**
 * PULSE's own Media3 AudioProcessor. It receives decoded PCM directly in the
 * DefaultAudioSink chain; it does not use Android AudioEffect EQ objects.
 */
public final class PulseNativeAudioProcessor extends bnr {
    private static final float[] FREQUENCIES = {
        31.5f, 63f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f
    };
    private static final float SUB_BASS_FREQUENCY = 38f;
    private static final float EQ_SMOOTHING = 0.22f;

    private int sampleRate;
    private int channelCount;
    private int encoding;
    private Biquad[][] eqFilters = new Biquad[0][];
    private Biquad[] subFilters = new Biquad[0];
    private final float[] currentEq = new float[10];
    private float currentSubBass;
    private boolean wasNativeActive;
    private static volatile boolean loggedFormat;
    private static volatile boolean loggedPcm;
    private static final String TAG = "YTPULSE_NATIVE";

    public PulseNativeAudioProcessor() {
        super();
    }

    /** Keep the sink's PCM format unchanged; only standard PCM16 and float are processed. */
    @Override
    protected bno j(bno format) {
        if (format == null || format.b < 8000 || format.c < 1 || format.c > 8) {
            clearFormat();
            app.ytpulse.extension.PulseNativeDiagnostics.rejectedFormat("invalid sample rate or channels");
            return bno.a;
        }
        if (format.d != 2 && format.d != 4) {
            clearFormat();
            app.ytpulse.extension.PulseNativeDiagnostics.rejectedFormat("unsupported PCM encoding " + format.d);
            return bno.a;
        }

        sampleRate = format.b;
        app.ytpulse.extension.PulseNativeDiagnostics.acceptedFormat(format.b, format.c, format.d);
        Log.i(TAG, "FORMAT accepted: rate=" + format.b + " channels=" + format.c + " encoding=" + format.d);
        loggedFormat = true;
        channelCount = format.c;
        encoding = format.d;
        eqFilters = new Biquad[channelCount][10];
        subFilters = new Biquad[channelCount];
        for (int channel = 0; channel < channelCount; channel++) {
            for (int band = 0; band < 10; band++) {
                eqFilters[channel][band] = new Biquad();
            }
            subFilters[channel] = new Biquad();
        }
        for (int i = 0; i < currentEq.length; i++) currentEq[i] = 0f;
        currentSubBass = 0f;
        wasNativeActive = false;
        return format;
    }

    @Override
    public void f(ByteBuffer input) {
        if (input == null || !input.hasRemaining() || !h()) return;

        final int bytesPerSample = encoding == 2 ? 2 : 4;
        final int frameSize = bytesPerSample * channelCount;
        final int byteCount = input.remaining();
        final int frames = byteCount / frameSize;
        final ByteBuffer output = k(byteCount);
        output.order(ByteOrder.nativeOrder());

        final boolean nativeActive;
        try {
            nativeActive = PulseSettings.engineEnabled.getValue()
                && PulseSettings.nativeEngineEnabled.getValue()
                && app.ytpulse.extension.PulseNativeProfile.isNativeReady();
        } catch (Throwable ignored) {
            output.put(input);
            output.flip();
            return;
        }

        app.ytpulse.extension.PulseNativeDiagnostics.pcmReceived(byteCount, frames, nativeActive);
        if (!loggedPcm) {
            Log.i(TAG, "PCM received: bytes=" + byteCount + " frames=" + frames + " nativeActive=" + nativeActive + " engine=" + PulseSettings.engineEnabled.getValue() + " native=" + PulseSettings.nativeEngineEnabled.getValue());
            loggedPcm = true;
        }

        if (!nativeActive) {
            wasNativeActive = false;
            output.put(input);
            output.flip();
            return;
        }

        try {
            ensureNativeProfileInitialized();
            updateFilters();
            if (wasNativeActive == false) Log.i(TAG, "DSP active: EQ31=" + PulseSettings.nativeEq31.getValue() + " EQ1k=" + PulseSettings.nativeEq1k.getValue() + " EQ16k=" + PulseSettings.nativeEq16k.getValue() + " SUB=" + PulseSettings.subBassDb.getValue());

            if (!wasNativeActive) {
                resetFilterState();
                wasNativeActive = true;
            }

            for (int frame = 0; frame < frames; frame++) {
                for (int channel = 0; channel < channelCount; channel++) {
                    float sample = encoding == 2
                        ? input.getShort() / 32768.0f
                        : input.getFloat();

                    float processed = sample;
                    for (int band = 0; band < 10; band++) {
                        processed = eqFilters[channel][band].process(processed);
                    }

                    // The extra low-frequency energy is saturated independently.
                    // Midrange and treble are never attenuated by a broadband compressor.
                    float boostedBass = subFilters[channel].process(processed);
                    float bassDelta = boostedBass - processed;
                    processed += softClipBassDelta(bassDelta);
                    processed = softClipOutput(processed);

                    if (encoding == 2) {
                        int pcm = Math.round(processed * 32767.0f);
                        pcm = Math.max(-32768, Math.min(32767, pcm));
                        output.putShort((short) pcm);
                    } else {
                        output.putFloat(Math.max(-1.0f, Math.min(1.0f, processed)));
                    }
                }
            }

            // Preserve any incomplete trailing bytes exactly.
            while (input.hasRemaining()) output.put(input.get());
        } catch (Throwable error) {
            app.ytpulse.extension.PulseNativeDiagnostics.error(error.toString());
            Log.e(TAG, "DSP processing failed; passing audio through", error);
            // Audio playback must continue even if a setting or filter update fails.
            output.clear();
            input.position(input.limit() - byteCount);
            output.put(input);
        }
        output.flip();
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

    public static synchronized void ensureNativeProfileInitialized() {
        app.ytpulse.extension.PulseNativeProfile.ensureInitialized();
    }

    private void clearFormat() {
        sampleRate = 0;
        channelCount = 0;
        encoding = 0;
        eqFilters = new Biquad[0][];
        subFilters = new Biquad[0];
    }

    private void resetFilterState() {
        for (Biquad[] channel : eqFilters) {
            for (Biquad filter : channel) filter.reset();
        }
        for (Biquad filter : subFilters) filter.reset();
    }

    @Override
    protected void l() {
        resetFilterState();
    }

    @Override
    protected void n() {
        clearFormat();
        resetFilterState();
    }

    private static float softClipBassDelta(float value) {
        float magnitude = Math.abs(value);
        if (magnitude <= 0.55f) return value;
        float limited = 0.55f + 0.34f
            * (float) Math.tanh((magnitude - 0.55f) / 0.34f);
        return Math.copySign(limited, value);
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

        void setLowShelf(int rate, float frequency, float gainDb) {
            if (Math.abs(gainDb) < 0.001f || frequency >= rate * 0.49f) {
                identity();
                return;
            }
            double a = Math.pow(10.0, gainDb / 40.0);
            double w0 = 2.0 * Math.PI * frequency / rate;
            double cos = Math.cos(w0);
            double sin = Math.sin(w0);
            double alpha = sin * 0.5 * Math.sqrt((a + 1.0 / a) * 0.0 + 2.0);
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
// Native DSP Beta validation build: processor behavior is intentionally unchanged pending runtime-chain verification.
