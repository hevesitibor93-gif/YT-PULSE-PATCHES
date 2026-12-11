package app.ytpulse.extension;

import android.media.audiofx.BassBoost;
import android.media.audiofx.Equalizer;
import android.media.audiofx.LoudnessEnhancer;
import android.os.Handler;
import android.os.Looper;

import app.reseam.runtime.Export;
import app.reseam.runtime.Reseam;
import app.reseam.runtime.Settings;
import app.ytpulse.settings.PulseSettings;

/**
 * Session-bound Android audio effects used by the PULSE playback integration.
 * Effects stay attached to the active player session and transition between
 * processed and transparent settings instead of being abruptly enabled/disabled.
 */
@SuppressWarnings("unused")
public final class PulseAudioSession {
    private static final int[] EQ_FREQUENCIES = {
        31_500, 63_000, 125_000, 250_000, 500_000,
        1_000_000, 2_000_000, 4_000_000, 8_000_000, 16_000_000
    };
    private static final int TRANSITION_STEPS = 20;
    private static final long TRANSITION_INTERVAL_MS = 10L;
    private static final Handler TRANSITION_HANDLER = new Handler(Looper.getMainLooper());

    private static int sessionId;
    private static Equalizer equalizer;
    private static BassBoost bassBoost;
    private static LoudnessEnhancer loudnessEnhancer;
    private static Settings settings;
    private static boolean listenerRegistered;
    private static boolean effectsEnabled;
    private static boolean nativeModeWasEnabled;
    private static int transitionGeneration;
    private static short[] appliedBandLevels = new short[0];
    private static short appliedBassStrength;
    private static int appliedOutputGain;

    private static final Settings.OnChangeListener LISTENER = key -> {
        synchronized (PulseAudioSession.class) {
            applySettings();
        }
    };

    private PulseAudioSession() {}

    @Export
    public static synchronized void onAudioSessionId(int id) {
        try {
            if (settings == null) {
                settings = Reseam.bundle("yt-pulse").getSettings();
            }
            if (!listenerRegistered) {
                settings.addOnChangeListener(LISTENER);
                listenerRegistered = true;
            }
            if (id == sessionId) {
                PulseNativeDiagnostics.audioSessionChanged(id);
                applySettings();
                return;
            }
            releaseEffects();
            sessionId = id;
            PulseNativeDiagnostics.audioSessionChanged(id);
            if (sessionId > 0 && !PulseSettings.nativeEngineEnabled.getValue()) createEffects();
            applySettings();
        } catch (Throwable ignored) {
            releaseEffects();
        }
    }

    /**
     * Create the chain in a transparent state and enable it only once.
     * User toggles thereafter change parameters gradually, avoiding a hard
     * audio-effect enable/disable edge while music is playing.
     */
    private static void createEffects() {
        try {
            equalizer = new Equalizer(0, sessionId);
            bassBoost = new BassBoost(0, sessionId);
            loudnessEnhancer = new LoudnessEnhancer(sessionId);

            if (equalizer != null) {
                final short bandCount = equalizer.getNumberOfBands();
                appliedBandLevels = new short[bandCount];
                for (short band = 0; band < bandCount; band++) {
                    equalizer.setBandLevel(band, (short) 0);
                    appliedBandLevels[band] = 0;
                }
            }
            if (bassBoost != null) {
                bassBoost.setStrength((short) 0);
                appliedBassStrength = 0;
            }
            if (loudnessEnhancer != null) {
                loudnessEnhancer.setTargetGain(0);
                appliedOutputGain = 0;
            }

            setEffectsEnabled(true);
        } catch (Throwable ignored) {
            releaseEffects();
        }
    }

    private static void applySettings() {
        if (sessionId <= 0 || settings == null) return;

        try {
            if (PulseSettings.nativeEngineEnabled.getValue()) {
                // Fade the Android chain to neutral before the Native PCM processor
                // activates, avoiding a short period where both engines stack.
                boolean hasAndroidEffects = equalizer != null || bassBoost != null
                    || loudnessEnhancer != null;
                if (hasAndroidEffects && !nativeModeWasEnabled) {
                    PulseNativeProfile.delayActivation(
                        TRANSITION_STEPS * TRANSITION_INTERVAL_MS + 30L
                    );
                }
                nativeModeWasEnabled = true;
                if (!hasAndroidEffects) return;
                short[] neutralBands = new short[
                    equalizer != null ? equalizer.getNumberOfBands() : appliedBandLevels.length
                ];
                startTransition(neutralBands, (short) 0, 0);
                final int generation = transitionGeneration;
                TRANSITION_HANDLER.postDelayed(() -> {
                    synchronized (PulseAudioSession.class) {
                        if (generation == transitionGeneration
                            && PulseSettings.nativeEngineEnabled.getValue()) {
                            releaseEffects();
                        }
                    }
                }, TRANSITION_STEPS * TRANSITION_INTERVAL_MS + 30L);
                return;
            }

            nativeModeWasEnabled = false;
            if (equalizer == null || bassBoost == null || loudnessEnhancer == null) {
                createEffects();
            }
            if (equalizer == null && bassBoost == null && loudnessEnhancer == null) return;

            final boolean enabled = PulseSettings.engineEnabled.getValue();
            final short[] targetBands = getTargetBandLevels(enabled);
            final short targetBass = enabled ? getTargetBassStrength() : 0;
            final int targetGain = enabled ? getTargetOutputGain() : 0;

            if (!effectsEnabled) {
                // A recovered chain is also initialized transparently.
                setNeutralParameters();
                setEffectsEnabled(true);
            }

            startTransition(targetBands, targetBass, targetGain);
        } catch (Throwable ignored) {
            releaseEffects();
        }
    }

    private static short[] getTargetBandLevels(boolean enabled) {
        if (equalizer == null) return new short[0];
        final short bandCount = equalizer.getNumberOfBands();
        final short[] result = new short[bandCount];
        final short[] range = equalizer.getBandLevelRange();

        for (short band = 0; band < bandCount; band++) {
            float db = 0f;
            if (enabled) {
                final int center = equalizer.getCenterFreq(band);
                int nearest = 0;
                int distance = Integer.MAX_VALUE;
                for (int i = 0; i < EQ_FREQUENCIES.length; i++) {
                    int next = Math.abs(center - EQ_FREQUENCIES[i]);
                    if (next < distance) {
                        distance = next;
                        nearest = i;
                    }
                }
                db = getEqGain(nearest);
            }
            int millibels = Math.round(db * 100f);
            result[band] = (short) Math.max(range[0], Math.min(range[1], millibels));
        }
        return result;
    }

    private static short getTargetBassStrength() {
        // Android BassBoost exposes a 0..1000 intensity value, not calibrated dB.
        // Preserve the existing Bass enhancement and let the new SUB BASS slider
        // independently add intensity into the remaining available range.
        float bassDb = Math.max(0f, Math.min(6f,
            PulseSettings.bassGainDb.getValue().floatValue()));
        float base = Math.max(0f, Math.min(1000f, bassDb / 12f * 1000f));
        float extraLevel = Math.max(0f, Math.min(24f,
            PulseSettings.androidSubBassLevel.getValue().floatValue()));
        float extra = (extraLevel / 24f) * (1000f - base);
        return (short) Math.max(0, Math.min(1000, Math.round(base + extra)));
    }

    private static int getTargetOutputGain() {
        float gainDb = Math.max(-3f, Math.min(4f,
            PulseSettings.outputGainDb.getValue().floatValue()));
        return Math.round(gainDb * 100f);
    }

    private static void startTransition(short[] targetBands, short targetBass, int targetGain) {
        final int generation = ++transitionGeneration;
        final short[] startBands = appliedBandLevels.clone();
        final short startBass = appliedBassStrength;
        final int startGain = appliedOutputGain;

        boolean unchanged = startBass == targetBass && startGain == targetGain
            && startBands.length == targetBands.length;
        if (unchanged) {
            for (int i = 0; i < startBands.length; i++) {
                if (startBands[i] != targetBands[i]) {
                    unchanged = false;
                    break;
                }
            }
        }
        if (unchanged) return;

        scheduleTransitionStep(
            generation, 1, startBands, targetBands, startBass, targetBass,
            startGain, targetGain
        );
    }

    private static void scheduleTransitionStep(
        final int generation,
        final int step,
        final short[] startBands,
        final short[] targetBands,
        final short startBass,
        final short targetBass,
        final int startGain,
        final int targetGain
    ) {
        TRANSITION_HANDLER.postDelayed(() -> {
            synchronized (PulseAudioSession.class) {
                if (generation != transitionGeneration || sessionId <= 0) return;
                try {
                    float fraction = Math.min(1f, step / (float) TRANSITION_STEPS);
                    short[] nextBands = new short[targetBands.length];
                    for (int i = 0; i < targetBands.length; i++) {
                        short start = i < startBands.length ? startBands[i] : 0;
                        nextBands[i] = (short) Math.round(
                            start + (targetBands[i] - start) * fraction
                        );
                    }
                    short nextBass = (short) Math.round(
                        startBass + (targetBass - startBass) * fraction
                    );
                    int nextGain = Math.round(
                        startGain + (targetGain - startGain) * fraction
                    );

                    applyParameters(nextBands, nextBass, nextGain);
                    appliedBandLevels = nextBands;
                    appliedBassStrength = nextBass;
                    appliedOutputGain = nextGain;

                    if (step < TRANSITION_STEPS) {
                        scheduleTransitionStep(
                            generation, step + 1, startBands, targetBands,
                            startBass, targetBass, startGain, targetGain
                        );
                    }
                } catch (Throwable ignored) {
                    releaseEffects();
                }
            }
        }, TRANSITION_INTERVAL_MS);
    }

    private static void applyParameters(short[] bands, short bass, int gain) {
        if (equalizer != null) {
            int count = Math.min(equalizer.getNumberOfBands(), bands.length);
            for (short band = 0; band < count; band++) {
                equalizer.setBandLevel(band, bands[band]);
            }
        }
        if (bassBoost != null) bassBoost.setStrength(bass);
        if (loudnessEnhancer != null) loudnessEnhancer.setTargetGain(gain);
    }

    private static void setNeutralParameters() {
        if (equalizer != null) {
            short count = equalizer.getNumberOfBands();
            appliedBandLevels = new short[count];
            for (short band = 0; band < count; band++) {
                equalizer.setBandLevel(band, (short) 0);
            }
        }
        if (bassBoost != null) {
            bassBoost.setStrength((short) 0);
            appliedBassStrength = 0;
        }
        if (loudnessEnhancer != null) {
            loudnessEnhancer.setTargetGain(0);
            appliedOutputGain = 0;
        }
    }

    private static float getEqGain(int index) {
        switch (index) {
            case 0: return PulseSettings.eq31.getValue().floatValue();
            case 1: return PulseSettings.eq63.getValue().floatValue();
            case 2: return PulseSettings.eq125.getValue().floatValue();
            case 3: return PulseSettings.eq250.getValue().floatValue();
            case 4: return PulseSettings.eq500.getValue().floatValue();
            case 5: return PulseSettings.eq1k.getValue().floatValue();
            case 6: return PulseSettings.eq2k.getValue().floatValue();
            case 7: return PulseSettings.eq4k.getValue().floatValue();
            case 8: return PulseSettings.eq8k.getValue().floatValue();
            default: return PulseSettings.eq16k.getValue().floatValue();
        }
    }

    private static void setEffectsEnabled(boolean enabled) {
        try { if (equalizer != null) equalizer.setEnabled(enabled); } catch (Throwable ignored) {}
        try { if (bassBoost != null) bassBoost.setEnabled(enabled); } catch (Throwable ignored) {}
        try { if (loudnessEnhancer != null) loudnessEnhancer.setEnabled(enabled); } catch (Throwable ignored) {}
        effectsEnabled = enabled;
        PulseNativeDiagnostics.androidEffectsState(enabled
            && (equalizer != null || bassBoost != null || loudnessEnhancer != null));
    }

    private static void releaseEffects() {
        transitionGeneration++;
        TRANSITION_HANDLER.removeCallbacksAndMessages(null);
        try { if (equalizer != null) equalizer.release(); } catch (Throwable ignored) {}
        try { if (bassBoost != null) bassBoost.release(); } catch (Throwable ignored) {}
        try { if (loudnessEnhancer != null) loudnessEnhancer.release(); } catch (Throwable ignored) {}
        equalizer = null;
        bassBoost = null;
        loudnessEnhancer = null;
        effectsEnabled = false;
        appliedBandLevels = new short[0];
        appliedBassStrength = 0;
        appliedOutputGain = 0;
        PulseNativeDiagnostics.androidEffectsState(false);
    }
}
