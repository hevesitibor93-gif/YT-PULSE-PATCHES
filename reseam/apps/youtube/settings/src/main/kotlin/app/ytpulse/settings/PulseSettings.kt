package app.ytpulse.settings

import app.reseam.patch.settings.SettingsGroup
import app.reseam.patch.settings.Slider
import app.reseam.patch.settings.TakesEffect
import app.reseam.patch.settings.number
import app.reseam.patch.settings.action
import app.reseam.patch.settings.toggle

object PulseSettings : SettingsGroup(PulseStrings) {
    val engineEnabled by toggle(default = true, key = "engine_enabled", takesEffect = TakesEffect.IMMEDIATELY)
    val nativeEngineEnabled by toggle(default = false, key = "native_engine_enabled", takesEffect = TakesEffect.IMMEDIATELY)
    val nativeProfileInitialized by toggle(default = false, key = "native_profile_initialized", takesEffect = TakesEffect.IMMEDIATELY)
    val nativeTrebleTuneApplied by toggle(default = false, key = "native_treble_tune_applied", takesEffect = TakesEffect.IMMEDIATELY)
    val nativeStereoWidth by number(
        default = 100.0,
        key = "native_stereo_width",
        slider = Slider(0.0, 200.0, 1.0, "%", dialog = false),
        takesEffect = TakesEffect.IMMEDIATELY,
    )
    val nativeReverbEnabled by toggle(default = false, key = "native_reverb_enabled", takesEffect = TakesEffect.IMMEDIATELY)
    val nativeReverbMix by number(
        default = 18.0,
        key = "native_reverb_mix",
        slider = Slider(0.0, 40.0, 1.0, "%", dialog = false),
        takesEffect = TakesEffect.IMMEDIATELY,
    )
    val nativeReverbRoom by number(
        default = 45.0,
        key = "native_reverb_room",
        slider = Slider(10.0, 100.0, 1.0, "%", dialog = false),
        takesEffect = TakesEffect.IMMEDIATELY,
    )
    val subBassDb by number(
        default = 0.0,
        key = "sub_bass_db",
        slider = Slider(0.0, 24.0, 0.5, "dB", dialog = false),
        takesEffect = TakesEffect.IMMEDIATELY,
    )
    val androidSubBassLevel by number(
        default = 0.0,
        key = "android_sub_bass_level",
        slider = Slider(0.0, 24.0, 0.5, "level", dialog = false),
        takesEffect = TakesEffect.IMMEDIATELY,
    )
    val outputGainDb by number(
        default = 0.0,
        key = "output_gain_db",
        slider = Slider(-3.0, 4.0, 0.5, "dB", dialog = false),
        takesEffect = TakesEffect.IMMEDIATELY,
    )
    val bassGainDb by number(
        default = 0.0,
        key = "bass_gain_db",
        slider = Slider(0.0, 6.0, 0.5, "dB", dialog = false),
        takesEffect = TakesEffect.IMMEDIATELY,
    )
    val equalizerControl by action(key = "equalizer_control")
    val eq31 by number(default = 0.0, key = "eq_31", slider = Slider(-12.0, 12.0, 0.5, "dB", dialog = true), takesEffect = TakesEffect.IMMEDIATELY)
    val eq63 by number(default = 0.0, key = "eq_63", slider = Slider(-12.0, 12.0, 0.5, "dB", dialog = true), takesEffect = TakesEffect.IMMEDIATELY)
    val eq125 by number(default = 0.0, key = "eq_125", slider = Slider(-12.0, 12.0, 0.5, "dB", dialog = true), takesEffect = TakesEffect.IMMEDIATELY)
    val eq250 by number(default = 0.0, key = "eq_250", slider = Slider(-12.0, 12.0, 0.5, "dB", dialog = true), takesEffect = TakesEffect.IMMEDIATELY)
    val eq500 by number(default = 0.0, key = "eq_500", slider = Slider(-12.0, 12.0, 0.5, "dB", dialog = true), takesEffect = TakesEffect.IMMEDIATELY)
    val eq1k by number(default = 0.0, key = "eq_1k", slider = Slider(-12.0, 12.0, 0.5, "dB", dialog = true), takesEffect = TakesEffect.IMMEDIATELY)
    val eq2k by number(default = 0.0, key = "eq_2k", slider = Slider(-12.0, 12.0, 0.5, "dB", dialog = true), takesEffect = TakesEffect.IMMEDIATELY)
    val eq4k by number(default = 0.0, key = "eq_4k", slider = Slider(-12.0, 12.0, 0.5, "dB", dialog = true), takesEffect = TakesEffect.IMMEDIATELY)
    val eq8k by number(default = 0.0, key = "eq_8k", slider = Slider(-12.0, 12.0, 0.5, "dB", dialog = true), takesEffect = TakesEffect.IMMEDIATELY)
    val eq16k by number(default = 0.0, key = "eq_16k", slider = Slider(-12.0, 12.0, 0.5, "dB", dialog = true), takesEffect = TakesEffect.IMMEDIATELY)
    val nativeEq31 by number(default = 0.0, key = "native_eq_31", slider = Slider(-12.0, 12.0, 0.5, "dB", dialog = true), takesEffect = TakesEffect.IMMEDIATELY)
    val nativeEq63 by number(default = 0.0, key = "native_eq_63", slider = Slider(-12.0, 12.0, 0.5, "dB", dialog = true), takesEffect = TakesEffect.IMMEDIATELY)
    val nativeEq125 by number(default = 0.0, key = "native_eq_125", slider = Slider(-12.0, 12.0, 0.5, "dB", dialog = true), takesEffect = TakesEffect.IMMEDIATELY)
    val nativeEq250 by number(default = 0.0, key = "native_eq_250", slider = Slider(-12.0, 12.0, 0.5, "dB", dialog = true), takesEffect = TakesEffect.IMMEDIATELY)
    val nativeEq500 by number(default = 0.0, key = "native_eq_500", slider = Slider(-12.0, 12.0, 0.5, "dB", dialog = true), takesEffect = TakesEffect.IMMEDIATELY)
    val nativeEq1k by number(default = 0.0, key = "native_eq_1k", slider = Slider(-12.0, 12.0, 0.5, "dB", dialog = true), takesEffect = TakesEffect.IMMEDIATELY)
    val nativeEq2k by number(default = 0.0, key = "native_eq_2k", slider = Slider(-12.0, 12.0, 0.5, "dB", dialog = true), takesEffect = TakesEffect.IMMEDIATELY)
    val nativeEq4k by number(default = 0.0, key = "native_eq_4k", slider = Slider(-12.0, 12.0, 0.5, "dB", dialog = true), takesEffect = TakesEffect.IMMEDIATELY)
    val nativeEq8k by number(default = 0.0, key = "native_eq_8k", slider = Slider(-12.0, 12.0, 0.5, "dB", dialog = true), takesEffect = TakesEffect.IMMEDIATELY)
    val nativeEq16k by number(default = 0.0, key = "native_eq_16k", slider = Slider(-12.0, 12.0, 0.5, "dB", dialog = true), takesEffect = TakesEffect.IMMEDIATELY)
}
