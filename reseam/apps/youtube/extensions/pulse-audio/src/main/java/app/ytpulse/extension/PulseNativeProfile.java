package app.ytpulse.extension;

import android.os.SystemClock;
import app.ytpulse.settings.PulseSettings;

/** Copies the existing Android EQ curve once to seed the independent Native profile. */
public final class PulseNativeProfile {
    private static volatile long nativeActivationDelayUntil;
    private PulseNativeProfile() {}

    public static void delayActivation(long delayMs) {
        nativeActivationDelayUntil = SystemClock.elapsedRealtime() + Math.max(0L, delayMs);
    }

    public static boolean isNativeReady() {
        return SystemClock.elapsedRealtime() >= nativeActivationDelayUntil;
    }

    public static synchronized void ensureInitialized() {
        if (!PulseSettings.nativeProfileInitialized.getValue()) {
        PulseSettings.nativeEq31.setValue(PulseSettings.eq31.getValue());
        PulseSettings.nativeEq63.setValue(PulseSettings.eq63.getValue());
        PulseSettings.nativeEq125.setValue(PulseSettings.eq125.getValue());
        PulseSettings.nativeEq250.setValue(PulseSettings.eq250.getValue());
        PulseSettings.nativeEq500.setValue(PulseSettings.eq500.getValue());
        PulseSettings.nativeEq1k.setValue(PulseSettings.eq1k.getValue());
        PulseSettings.nativeEq2k.setValue(PulseSettings.eq2k.getValue());
        PulseSettings.nativeEq4k.setValue(PulseSettings.eq4k.getValue());
        PulseSettings.nativeEq8k.setValue(PulseSettings.eq8k.getValue());
        PulseSettings.nativeEq16k.setValue(PulseSettings.eq16k.getValue());
        // Carry the current Android bass amount into Native SUB BASS as a starting point.
        double initialSubBass = Math.max(0.0, Math.min(24.0,
            PulseSettings.bassGainDb.getValue()));
        PulseSettings.subBassDb.setValue(initialSubBass);
        PulseSettings.nativeProfileInitialized.setValue(true);
        }
        // One-time gentle treble refinement for the Native DSP profile.
        if (!PulseSettings.nativeTrebleTuneApplied.getValue()) {
            PulseSettings.nativeEq4k.setValue(
                PulseSettings.nativeEq4k.getValue() + 0.5
            );
            PulseSettings.nativeEq8k.setValue(
                PulseSettings.nativeEq8k.getValue() + 1.0
            );
            PulseSettings.nativeEq16k.setValue(
                PulseSettings.nativeEq16k.getValue() + 0.5
            );
            PulseSettings.nativeTrebleTuneApplied.setValue(true);
        }
    }
}