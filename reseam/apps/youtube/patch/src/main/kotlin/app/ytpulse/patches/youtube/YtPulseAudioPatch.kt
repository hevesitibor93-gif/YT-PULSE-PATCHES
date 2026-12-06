package app.ytpulse.patches.youtube

import app.morphe.patches.youtube.player.overlaybuttons.overlayButtonsPatch
import app.morphe.patches.youtube.utils.settings.settingsPatch
import app.reseam.patch.Type
import app.reseam.patch.after
import app.reseam.patch.klass
import app.reseam.patch.method
import app.reseam.patch.dex.Opcode
import app.reseam.patch.patch
import app.reseam.patch.point
import app.reseam.patch.redirectTo
import app.reseam.patch.settings.Reseam
import app.reseam.patch.settings.section
import app.reseam.patch.settings.settingsHost
import app.reseam.patch.settings.opensSettings
import app.ytpulse.extension.bindings.PulseAudioSession
import app.ytpulse.settings.PulseSettings
import app.ytpulse.settings.PulseStrings

private const val ORIGINAL_PACKAGE = "com.google.android.youtube"

/** Redirects the marked AndroidX Preference intent into the YT PULSE settings host. */
private val pulsePreferencePerformClick = method("YT PULSE preference click") {
    inClass(klass("androidx.preference.Preference"))
    params()
    returns(Type.Void)
    calls {
        owner("android.content.Context")
        name("startActivity")
    }
}


/** Reseam settings host for the YT PULSE Control Center. */
val ytPulseSettingsHost = settingsHost("youtube") {
    compatibleWith(ORIGINAL_PACKAGE)
    // RVX rebuilds/copies the YouTube settings XML. Run it before inserting our entry.
    dependsOn(settingsPatch)
    install {
        resources.addString("yt_pulse_control_center_title", "YT PULSE Control Center")
        listOf("settings_fragment", "settings_fragment_cairo")
            .filter { resources.exists("xml", it) }
            .forEach { xmlName ->
                resources.editXml("xml", xmlName) {
                    val row = createElement("Preference").apply {
                        this["android:key"] = "yt_pulse_control_center"
                        this["android:title"] = "@string/yt_pulse_control_center_title"
                        appendChild(createElement("intent").apply { opensSettings() })
                    }
                    val first = root.children.firstOrNull()
                    if (first != null) root.insertBefore(row, first) else root.appendChild(row)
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
    invoke {
        owner("Landroid/media/AudioTrack;")
        name("getAudioSessionId")
        params()
        returns("I")
    }
    then { opcode(Opcode.MOVE_RESULT) }
}

/** Connects the PULSE audio-effects engine and player shortcut to YouTube. */
val ytPulseAudioPatch = patch(YoutubePatchStrings.ytPulseAudioEngine) {
    description(YoutubePatchStrings.ytPulseAudioEngineDescription)
    compatibleWith(ORIGINAL_PACKAGE)
    dependsOn(ytPulseSettingsHost, overlayButtonsPatch)
    settings(
        ytPulseSettingsHost,
        section(
            PulseStrings.pulseEngine,
            PulseSettings.engineEnabled,
            PulseSettings.outputGainDb,
            PulseSettings.bassGainDb,
        ),
        section(
            PulseStrings.equalizer,
            PulseSettings.eq31,
            PulseSettings.eq63,
            PulseSettings.eq125,
            PulseSettings.eq250,
            PulseSettings.eq500,
            PulseSettings.eq1k,
            PulseSettings.eq2k,
            PulseSettings.eq4k,
            PulseSettings.eq8k,
            PulseSettings.eq16k,
        ),
    )

    execute {
        pulsePreferencePerformClick.point {
            invokeVirtual { name("startActivity") }
        }.redirectTo(Reseam.startActivity)
        audioTrackSessionIdPoint.captureAs("audioSessionId").after {
            PulseAudioSession.onAudioSessionId(capture("audioSessionId"))
        }

        // Add the custom PULSE waveform shortcut immediately before YouTube's captions control.
        resources.addString("yt_pulse_button_title", "PULSE Equalizer")
        listOf(
            "youtube_controls_bottom_ui_container",
            "youtube_video_exploder_controls_bottom_ui_container",
        ).filter { resources.exists("layout", it) }.forEach { layoutName ->
            resources.editXml("layout", layoutName) {
                val row = findByTag("LinearLayout").first()
                val captionsControl = row.children.firstOrNull { child ->
                    val viewId = child["android:id"] ?: ""
                    viewId.contains("caption", ignoreCase = true) ||
                        viewId.contains("subtitle", ignoreCase = true)
                }
                val button = createElement("app.ytpulse.extension.PulsePlayerButton").apply {
                    this["android:id"] = "@+id/yt_pulse_button"
                    this["android:contentDescription"] = "@string/yt_pulse_button_title"
                    this["android:layout_width"] = "40.0dip"
                    this["android:layout_height"] = "40.0dip"
                    this["android:layout_gravity"] = "center_vertical"
                    this["android:layout_marginEnd"] = "2.0dip"
                    this["android:src"] = "@drawable/yt_pulse_button"
                    this["android:background"] = "@drawable/revanced_overlay_button_background"
                    this["android:scaleType"] = "center"
                    this["style"] = "@style/YouTubePlayerButton"
                }
                if (captionsControl != null) {
                    row.insertBefore(button, captionsControl)
                } else {
                    // Safe fallback for layouts where the captions view has a different resource ID.
                    val last = row.children.lastOrNull()
                    if (last != null) row.insertBefore(button, last) else row.appendChild(button)
                }
            }
        }
    }
}
