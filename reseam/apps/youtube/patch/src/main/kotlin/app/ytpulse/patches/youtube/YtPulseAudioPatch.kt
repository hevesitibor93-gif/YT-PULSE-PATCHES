package app.ytpulse.patches.youtube

import app.morphe.patches.youtube.player.overlaybuttons.overlayButtonsPatch
import app.morphe.patches.youtube.utils.settings.settingsPatch
import app.reseam.patch.*
import app.reseam.patch.dex.Opcode
import app.reseam.patch.patch
import app.reseam.patch.settings.section
import app.reseam.patch.settings.settingsHost
import app.reseam.patch.settings.opensSettings
import app.ytpulse.extension.bindings.PulseAudioSession
import app.ytpulse.settings.PulseSettings
import app.ytpulse.settings.PulseStrings

private const val ORIGINAL_PACKAGE = "com.google.android.youtube"

/** Reseam settings host for the YT PULSE Control Center. */
val ytPulseSettingsHost = settingsHost("youtube") {
    compatibleWith(ORIGINAL_PACKAGE)
    dependsOn(settingsPatch)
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

        listOf("settings_fragment", "settings_fragment_cairo")
            .filter { resources.exists("xml", it) }
            .forEach { xmlName ->
                resources.editXml("xml", xmlName) {
                    val row = createElement("Preference").apply {
                        this["android:key"] = "yt_pulse_control_center"
                        this["android:title"] = "@string/yt_pulse_control_center_title"
                        this["android:icon"] = "@drawable/yt_pulse_control_center_icon"
                        this["android:iconSpaceReserved"] = "true"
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
    invokeVirtual {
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
        audioTrackSessionIdPoint.captureAs("audioSessionId").after {
            call(PulseAudioSession.onAudioSessionId, capture("audioSessionId"))
        }

        // Put PULSE beside the native CC button in the upper-right player controls.
        resources.addString("yt_pulse_button_title", "PULSE Equalizer")
        var inserted = false
        // Search the compiled XML resources by the native CC view ID. YouTube renames
        // resource file paths in release APKs, so do not depend on a layout filename.
        for (xmlPath in resources.xmlFilesWith("android:id")) {
            if (inserted) break
            resources.editXml(xmlPath) {
                val candidateTags = listOf("ImageView", "FrameLayout", "LinearLayout", "View")
                val captionsControl = candidateTags
                    .flatMap { findByTag(it) }
                    .firstOrNull { element ->
                        val viewId = element["android:id"] ?: ""
                        viewId.contains("youtube_controls_overlay_subtitle_button", ignoreCase = true) ||
                            viewId.contains("player_subtitle_button", ignoreCase = true)
                    }
                val parent = captionsControl?.parent
                if (captionsControl != null && parent != null) {
                    val button = createElement("app.ytpulse.extension.PulsePlayerButton").apply {
                        this["android:id"] = "@+id/yt_pulse_button"
                        this["android:contentDescription"] = "@string/yt_pulse_button_title"

                        // Match the native CC control's footprint, style and spacing.
                        listOf(
                            "android:layout_width",
                            "android:layout_height",
                            "android:layout_marginStart",
                            "android:layout_marginEnd",
                            "android:layout_gravity",
                            "android:padding",
                            "android:background",
                            "style",
                        ).forEach { attribute ->
                            captionsControl[attribute]?.let { this[attribute] = it }
                        }
                        if (this["android:layout_width"] == null) this["android:layout_width"] = "48.0dip"
                        if (this["android:layout_height"] == null) this["android:layout_height"] = "48.0dip"
                        this["android:gravity"] = "center"
                        this["android:scaleType"] = "centerInside"
                    }
                    parent.insertBefore(button, captionsControl)
                    inserted = true
                }
            }
        }

        if (inserted) {
            log.info("Placed the PULSE EQ shortcut beside the upper-right captions control.")
        } else {
            log.warn("Could not locate the captions control in the player overlay layouts; no misplaced bottom-row shortcut was added.")
        }
    }
}
