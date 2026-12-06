package app.ytpulse.patches.youtube

import app.morphe.patches.shared.copyResources
import app.morphe.patches.youtube.player.overlaybuttons.overlayButtonsPatch
import app.morphe.patches.youtube.utils.playercontrols.injectControl
import app.morphe.patches.youtube.utils.playercontrols.playerControlsPatch
import app.morphe.patches.youtube.utils.settings.settingsPatch
import app.reseam.patch.Type
import app.reseam.patch.after
import app.reseam.patch.klass
import app.reseam.patch.method
import app.reseam.patch.dex.Opcode
import app.reseam.patch.patch
import app.reseam.patch.point
import app.reseam.patch.settings.section
import app.reseam.patch.settings.settingsHost
import app.reseam.patch.settings.opensSettings
import app.ytpulse.extension.bindings.PulseAudioSession
import app.ytpulse.extension.bindings.PulsePlayerButton
import app.ytpulse.settings.PulseSettings
import app.ytpulse.settings.PulseStrings

private const val ORIGINAL_PACKAGE = "com.google.android.youtube"

/** Reseam settings host for the YT PULSE Control Center. */
val ytPulseSettingsHost = settingsHost("youtube") {
    compatibleWith(ORIGINAL_PACKAGE)
    // RVX rebuilds/copies the YouTube settings XML. Run it before inserting our entry.
    dependsOn(settingsPatch)
    settings(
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
    dependsOn(ytPulseSettingsHost, overlayButtonsPatch, playerControlsPatch)

    execute {
        audioTrackSessionIdPoint.captureAs("audioSessionId").after {
            PulseAudioSession.onAudioSessionId(capture("audioSessionId"))
        }

        // Add a small PULSE shortcut to the existing video-player overlay row.
        resources.copyResources("youtube/pulsebutton", "drawable", "yt_pulse_button.xml")
        resources.addString("yt_pulse_button_title", "PULSE DSP")
        listOf(
            "youtube_controls_bottom_ui_container",
            "youtube_video_exploder_controls_bottom_ui_container",
        ).filter { resources.exists("layout", it) }.forEach { layoutName ->
            resources.editXml("layout", layoutName) {
                val row = findByTag("LinearLayout").first()
                val first = row.children.firstOrNull()
                val button = createElement("com.google.android.libraries.youtube.common.ui.TouchImageView").apply {
                    this["android:id"] = "@+id/yt_pulse_button"
                    this["android:contentDescription"] = "@string/yt_pulse_button_title"
                    this["android:paddingTop"] = "12.0dip"
                    this["android:paddingBottom"] = "12.0dip"
                    this["android:layout_width"] = "48.0dip"
                    this["android:layout_height"] = "48.0dip"
                    this["android:src"] = "@drawable/yt_pulse_button"
                    this["android:background"] = "@drawable/revanced_overlay_button_background"
                    this["android:scaleType"] = "center"
                    this["style"] = "@style/YouTubePlayerButton"
                }
                val placeholder = createElement("View").apply {
                    this["android:id"] = "@+id/yt_pulse_button_placeholder"
                    this["android:visibility"] = "gone"
                    this["android:layout_width"] = "48.0dip"
                    this["android:layout_height"] = "48.0dip"
                }
                if (first != null) {
                    row.insertBefore(button, first)
                    row.insertBefore(placeholder, first)
                } else {
                    row.appendChild(button)
                    row.appendChild(placeholder)
                }
            }
        }

        injectControl(
            PulsePlayerButton.initializeButton,
            PulsePlayerButton.setVisibility,
            PulsePlayerButton.setVisibilityImmediate,
            PulsePlayerButton.setVisibilityNegatedImmediate,
            topControl = false,
        )
    }
}
