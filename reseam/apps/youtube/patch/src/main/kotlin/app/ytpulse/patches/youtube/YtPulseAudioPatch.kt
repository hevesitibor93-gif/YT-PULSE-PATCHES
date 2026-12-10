package app.ytpulse.patches.youtube

import app.morphe.patches.youtube.utils.settings.settingsPatch
import app.reseam.patch.*
import app.reseam.patch.dex.Opcode
import app.reseam.patch.patch
import app.reseam.patch.settings.section
import app.reseam.patch.settings.Brand
import app.reseam.patch.settings.Color
import app.reseam.patch.settings.ColorScheme
import app.reseam.patch.settings.settingsHost
import app.reseam.patch.settings.opensSettings
import app.reseam.patch.settings.stored
import app.reseam.patch.settings.onAction
import app.ytpulse.extension.bindings.PulseAudioSession
import app.ytpulse.settings.PulseSettings
import app.ytpulse.settings.PulseStrings

private const val ORIGINAL_PACKAGE = "com.google.android.youtube"

/** RVX's green Material palette, applied to the PULSE settings host as well. */
private val pulseRvxBrand = Brand(
    name = "YT PULSE",
    light = ColorScheme(
        primary = Color.hex("#456900"),
        onPrimary = Color.hex("#FFFFFF"),
        primaryContainer = Color.hex("#A9F900"),
        onPrimaryContainer = Color.hex("#334F00"),
        secondaryContainer = Color.hex("#CFEBC1"),
        onSecondaryContainer = Color.hex("#364D2E"),
        surface = Color.hex("#F7FCE8"),
        surfaceContainerLow = Color.hex("#F1F6E2"),
        surfaceContainer = Color.hex("#ECF0DC"),
        surfaceContainerHigh = Color.hex("#E6EAD7"),
        surfaceContainerHighest = Color.hex("#E0E5D1"),
        onSurface = Color.hex("#191D11"),
        onSurfaceVariant = Color.hex("#434938"),
        outline = Color.hex("#737A66"),
        outlineVariant = Color.hex("#C3C9B3"),
        error = Color.hex("#BA1A1A"),
        onError = Color.hex("#FFFFFF"),
        errorContainer = Color.hex("#FFDAD6"),
        onErrorContainer = Color.hex("#93000A"),
        scrim = Color.hex("#000000"),
    ),
    dark = ColorScheme(
        primary = Color.hex("#94DB00"),
        onPrimary = Color.hex("#223600"),
        primaryContainer = Color.hex("#334F00"),
        onPrimaryContainer = Color.hex("#A9F900"),
        secondaryContainer = Color.hex("#364D2E"),
        onSecondaryContainer = Color.hex("#CFEBC1"),
        surface = Color.hex("#10150A"),
        surfaceContainerLow = Color.hex("#191D11"),
        surfaceContainer = Color.hex("#1D2115"),
        surfaceContainerHigh = Color.hex("#272C1F"),
        surfaceContainerHighest = Color.hex("#323629"),
        onSurface = Color.hex("#E0E5D1"),
        onSurfaceVariant = Color.hex("#C3C9B3"),
        outline = Color.hex("#8D937F"),
        outlineVariant = Color.hex("#434938"),
        error = Color.hex("#FFB4AB"),
        onError = Color.hex("#690005"),
        errorContainer = Color.hex("#93000A"),
        onErrorContainer = Color.hex("#FFDAD6"),
        scrim = Color.hex("#000000"),
    ),
)

/** Reseam settings host for the YT PULSE Control Center. */
val ytPulseSettingsHost = settingsHost("youtube") {
    compatibleWith(ORIGINAL_PACKAGE)
    dependsOn(settingsPatch)
    brand(pulseRvxBrand)
    layout(
        section(PulseStrings.pulseEngine, PulseSettings.engineEnabled, PulseSettings.outputGainDb, PulseSettings.bassGainDb),
        section(PulseStrings.equalizer, PulseSettings.equalizerControl),
        section(PulseStrings.smartRecommendations, PulseSettings.smartRecommendationsEnabled),
        stored(PulseSettings.eq31),
        stored(PulseSettings.eq63),
        stored(PulseSettings.eq125),
        stored(PulseSettings.eq250),
        stored(PulseSettings.eq500),
        stored(PulseSettings.eq1k),
        stored(PulseSettings.eq2k),
        stored(PulseSettings.eq4k),
        stored(PulseSettings.eq8k),
        stored(PulseSettings.eq16k),
    )
    install {
        resources.addString("yt_pulse_control_center_title", "PULSE Control Center")
        resources.addFile(
            "drawable",
            "yt_pulse_control_center_icon",
            "res/yt_pulse_control_center_icon.xml",
            """<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#FFB8C0CC"
        android:pathData="M3,10h2v4H3zM7,6h2v12H7zM11,3h2v18h-2zM15,7h2v10h-2zM19,10h2v4h-2z"/>
</vector>""".toByteArray(),
        )

        val settingsXmlCandidates = listOf(
            "settings_fragment", "settings_fragment_cairo", "settings_fragment_legacy",
            "settings_fragment_v2", "settings_fragment_cairo_v2",
            "settings_fragment_new", "settings_fragment_cairo_new",
            "settings_fragment_modern", "settings_fragment_cairo_modern",
        )
        // Preference intent routing is handled by RVX SettingsEntry, scoped to Preference.performClick.
        settingsXmlCandidates.forEach { name ->
            log.info("PULSE settings host lookup: xml/$name exists=${resources.exists("xml", name)}")
        }
        settingsXmlCandidates
            .filter { resources.exists("xml", it) }
            .forEach { xmlName ->
                resources.editXml("xml", xmlName) {
                    val row = createElement("Preference").apply {
                        this["android:key"] = "yt_pulse_control_center"
                        this["android:title"] = "@string/yt_pulse_control_center_title"
                        this["android:icon"] = "@drawable/yt_pulse_control_center_icon"
                        this["android:layout"] = "@layout/preference_with_icon"
                        this["android:persistent"] = "false"
                        this["android:selectable"] = "true"
                        appendChild(createElement("intent").apply { opensSettings() })
                    }
                    // Match RVX's own settings-entry integration: insert the marked
                    // Preference as the first direct child of the PreferenceScreen.
                    // YouTube 21.45.90 wraps its native rows in section categories, but
                    // nesting a custom Preference inside one bypasses RVX's page adapter.
                    val first = root.children.firstOrNull()
                    if (first != null) root.insertBefore(row, first) else root.appendChild(row)
                    log.info("PULSE Control Center inserted as first PreferenceScreen entry in xml/$xmlName")
                }
            }
    }
}

/** Media3 DefaultAudioSink: obtains the session ID of the active AudioTrack. */
private val audioTrackReleaseThreadClass = klass("YT PULSE AudioTrack release thread") {
    strings("ExoPlayer:AudioTrackReleaseThread")
}

private val audioTrackSessionIdMethod = method("YT PULSE AudioTrack session ID") {
    inClass(audioTrackReleaseThreadClass)
    calls {
        owner("Landroid/media/AudioTrack;")
        name("getAudioSessionId")
        params()
        returns("I")
    }
    opcode(Opcode.MOVE_RESULT)
}

private val audioTrackSessionIdPoint = audioTrackSessionIdMethod.point {
    invokeVirtual {
        owner("Landroid/media/AudioTrack;")
        name("getAudioSessionId")
        params()
        returns("I")
    }
    then { opcode(Opcode.MOVE_RESULT) }
}

/** Connects the PULSE audio-effects engine and native player settings flyout. */
val ytPulseAudioPatch = patch(YoutubePatchStrings.ytPulseAudioEngine) {
    description(YoutubePatchStrings.ytPulseAudioEngineDescription)
    compatibleWith(ORIGINAL_PACKAGE)
    dependsOn(ytPulseSettingsHost)
    settings(
        ytPulseSettingsHost,
        section(
            PulseStrings.pulseEngine,
            PulseSettings.engineEnabled,
            PulseSettings.outputGainDb,
            PulseSettings.bassGainDb,
        ),
        section(PulseStrings.equalizer, PulseSettings.equalizerControl),
        section(PulseStrings.smartRecommendations, PulseSettings.smartRecommendationsEnabled),
        stored(PulseSettings.eq31),
        stored(PulseSettings.eq63),
        stored(PulseSettings.eq125),
        stored(PulseSettings.eq250),
        stored(PulseSettings.eq500),
        stored(PulseSettings.eq1k),
        stored(PulseSettings.eq2k),
        stored(PulseSettings.eq4k),
        stored(PulseSettings.eq8k),
        stored(PulseSettings.eq16k),
    )

    execute {
        onAction(PulseSettings.equalizerControl) {
            callStatic(
                "app.ytpulse.extension.PulseEqualizerDialog",
                "show",
                "(Landroid/app/Activity;)V",
                activity,
            )
        }

        audioTrackSessionIdPoint.captureAs("audioSessionId").after {
            call(PulseAudioSession.onAudioSessionId, capture("audioSessionId"))
        }

        // Keep RVX's native player layout unchanged. Add only a transparent tap
        // proxy over the native overflow gear; the PULSE EQ row is injected into
        // RVX's own flyout menu at runtime (Dialog and PopupWindow variants).
        if (resources.exists("layout", "player_overflow_button_container")) {
            resources.editXml("layout", "player_overflow_button_container") {
                val gear = root.children.firstOrNull {
                    it.tag.endsWith("TouchImageView")
                }
                val alreadyAdded = root.children.any {
                    it["android:id"] == "@+id/yt_pulse_overflow_proxy"
                }
                if (gear != null && !alreadyAdded) {
                    root.appendChild(createElement("app.ytpulse.extension.PulseOverflowProxy").apply {
                        this["android:id"] = "@+id/yt_pulse_overflow_proxy"
                        this["android:layout_width"] = "@dimen/controls_overlay_action_button_size"
                        this["android:layout_height"] = "@dimen/controls_overlay_action_button_size"
                        this["android:background"] = "@android:color/transparent"
                        this["android:clickable"] = "true"
                        this["android:focusable"] = "false"
                        this["android:importantForAccessibility"] = "no"
                        this["app:layout_constraintStart_toStartOf"] = "@id/new_player_overflow_button"
                        this["app:layout_constraintEnd_toEndOf"] = "@id/new_player_overflow_button"
                        this["app:layout_constraintTop_toTopOf"] = "@id/new_player_overflow_button"
                        this["app:layout_constraintBottom_toBottomOf"] = "@id/new_player_overflow_button"
                    })
                    log.info("PULSE tap proxy attached to RVX native player overflow gear.")
                } else {
                    log.warn("PULSE overflow proxy not added: gear missing or proxy already exists.")
                }
            }
        } else {
            log.warn("PULSE player overflow container layout missing.")
        }


    }
}

// Build trigger: verify the YouTube 21.45.90 player and settings integration fixes.
// Automatic build workflow is now present on this branch.
