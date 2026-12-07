package app.ytpulse.extension;

import android.media.audiofx.BassBoost;
import android.media.audiofx.Equalizer;
import android.media.audiofx.LoudnessEnhancer;

import app.reseam.runtime.Export;
import app.reseam.runtime.Reseam;
import app.reseam.runtime.Settings;
import app.ytpulse.settings.PulseSettings;

/**
 * Session-bound Android audio effects used by the first live PULSE playback integration.
 * The effects are always attached to the player session, never to global session 0.
 */
@SuppressWarnings("unused")
public final class PulseAudioSession {
    private static final int[] EQ_FREQUENCIES = {
        31_500, 63_000, 125_000, 250_000, 500_000,
        1_000_000, 2_000_000, 4_000_000, 8_000_000, 16_000_000
    };

    private static int sessionId;
    private static Equalizer equalizer;
    private static BassBoost bassBoost;
    private static LoudnessEnhancer loudnessEnhancer;
    private static Settings settings;
    private static boolean listenerRegistered;
    private static boolean effectsEnabled;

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
                applySettings();
                return;
            }
            releaseEffects();
            sessionId = id;
            if (sessionId > 0) createEffects();
            applySettings();
        } catch (Throwable ignored) {
            releaseEffects();
        }
    }

    private static void createEffects() {
        try {
            equalizer = new Equalizer(0, sessionId);
            bassBoost = new BassBoost(0, sessionId);
            loudnessEnhancer = new LoudnessEnhancer(sessionId);
        } catch (Throwable ignored) {
            releaseEffects();
        }
    }

    private static void applySettings() {
        if (sessionId <= 0 || settings == null) return;
        final boolean enabled = PulseSettings.engineEnabled.getValue();
        if (!enabled) {
            if (effectsEnabled) setEnabled(false);
            effectsEnabled = false;
            return;
        }

        try {
            if (equalizer == null || bassBoost == null || loudnessEnhancer == null) {
                createEffects();
            }
            if (equalizer == null && bassBoost == null && loudnessEnhancer == null) return;

            // Configure every effect before enabling a newly-created or re-enabled chain.
            // This prevents a stale LoudnessEnhancer/BassBoost state from briefly reaching
            // the headphones when the user turns PULSE on.
            if (equalizer != null) {
                final short[] range = equalizer.getBandLevelRange();
                final short bandCount = equalizer.getNumberOfBands();
                for (short band = 0; band < bandCount; band++) {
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
                    float db = getEqGain(nearest);
                    int millibels = Math.round(db * 100f);
                    millibels = Math.max(range[0], Math.min(range[1], millibels));
                    equalizer.setBandLevel(band, (short) millibels);
                }
            }

            if (bassBoost != null) {
                float bassDb = Math.max(0f, Math.min(6f, PulseSettings.bassGainDb.getValue().floatValue()));
                short strength = (short) Math.max(0, Math.min(1000, Math.round(bassDb / 12f * 1000f)));
                bassBoost.setStrength(strength);
            }

            if (loudnessEnhancer != null) {
                float gainDb = Math.max(-3f, Math.min(4f, PulseSettings.outputGainDb.getValue().floatValue()));
                int millibels = Math.round(gainDb * 100f);
                loudnessEnhancer.setTargetGain(millibels);
            }

            if (!effectsEnabled) {
                setEnabled(true);
                effectsEnabled = true;
            }
        } catch (Throwable ignored) {
            releaseEffects();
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

    private static void setEnabled(boolean enabled) {
        try { if (equalizer != null) equalizer.setEnabled(enabled); } catch (Throwable ignored) {}
        try { if (bassBoost != null) bassBoost.setEnabled(enabled); } catch (Throwable ignored) {}
        try { if (loudnessEnhancer != null) loudnessEnhancer.setEnabled(enabled); } catch (Throwable ignored) {}
    }

    private static void releaseEffects() {
        try { if (equalizer != null) equalizer.release(); } catch (Throwable ignored) {}
        try { if (bassBoost != null) bassBoost.release(); } catch (Throwable ignored) {}
        try { if (loudnessEnhancer != null) loudnessEnhancer.release(); } catch (Throwable ignored) {}
        equalizer = null;
        bassBoost = null;
        loudnessEnhancer = null;
        effectsEnabled = false;
    }
}
