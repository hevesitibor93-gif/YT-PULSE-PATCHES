package app.ytpulse.patches.youtube

import app.morphe.patches.youtube.utils.settings.settingsPatch
import app.morphe.patches.youtube.general.downloads.downloadActionsPatch
import app.reseam.patch.*
import app.reseam.patch.dex.Opcode
import app.reseam.patch.patch
import app.reseam.patch.settings.section
import app.reseam.patch.settings.settingsHost
import app.reseam.patch.settings.opensSettings
import app.reseam.patch.settings.stored
import app.reseam.patch.settings.onAction
import app.ytpulse.extension.bindings.PulseAudioSession
import app.ytpulse.settings.PulseSettings
import app.ytpulse.settings.PulseStrings

private const val ORIGINAL_PACKAGE = "com.google.android.youtube"

/** Reseam settings host for the YT PULSE Control Center. */
val ytPulseSettingsHost = settingsHost("youtube") {
    compatibleWith(ORIGINAL_PACKAGE)
    dependsOn(settingsPatch)
    layout(
        section(PulseStrings.pulseEngine, PulseSettings.engineEnabled, PulseSettings.outputGainDb, PulseSettings.bassGainDb),
        section(PulseStrings.equalizer, PulseSettings.equalizerControl),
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

        listOf("settings_fragment", "settings_fragment_cairo", "settings_fragment_legacy")
            .filter { resources.exists("xml", it) }
            .forEach { xmlName ->
                resources.editXml("xml", xmlName) {
                    val row = createElement("Preference").apply {
                        this["android:key"] = "yt_pulse_control_center"
                        this["android:title"] = "@string/yt_pulse_control_center_title"
                        this["android:icon"] = "@drawable/yt_pulse_control_center_icon"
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

/** Connects the PULSE audio-effects engine and native player settings flyout. */
val ytPulseAudioPatch = patch(YoutubePatchStrings.ytPulseAudioEngine) {
    description(YoutubePatchStrings.ytPulseAudioEngineDescription)
    compatibleWith(ORIGINAL_PACKAGE)
    dependsOn(ytPulseSettingsHost, downloadActionsPatch)
    settings(
        ytPulseSettingsHost,
        section(
            PulseStrings.pulseEngine,
            PulseSettings.engineEnabled,
            PulseSettings.outputGainDb,
            PulseSettings.bassGainDb,
        ),
        section(PulseStrings.equalizer, PulseSettings.equalizerControl),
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

        // Keep YouTube's original gear button and forward its tap before adding the PULSE row.
        val playerLayouts = listOf(
            "youtube_controls_layout",
            "youtube_cf_minimal_impact_controls_layout",
            "youtube_cf_navigation_improvement_controls_layout",
            "youtube_portrait_fullscreen_only_controls_layout",
        )
        var proxyCount = 0
        playerLayouts.forEach { layoutName ->
            val exists = resources.exists("layout", layoutName)
            log.info("PULSE player layout lookup: $layoutName exists=$exists")
            if (!exists) return@forEach
            resources.editXml("layout", layoutName) {
                val childSummary = root.children.joinToString(" | ") {
                    "${it.tag} id=${it["android:id"]} src=${it["android:src"]} desc=${it["android:contentDescription"]}"
                }
                log.info("PULSE layout $layoutName root=${root.tag} directChildren=${root.children.size}: $childSummary")
                // Resource IDs can be emitted as numeric references in release APKs.
                // Identify the native gear by its player overflow button ID and TouchImageView class.
                val hasGear = root.children.any {
                    it.tag.endsWith("TouchImageView") &&
                        (it["android:id"]?.contains("player_overflow_button") == true ||
                         it["android:contentDescription"]?.contains("accessibility_overflow") == true ||
                         it["android:src"]?.contains("gear_white_24") == true)
                }
                val alreadyAdded = root.children.any {
                    it["android:id"] == "@+id/yt_pulse_overflow_proxy"
                }
                val hasPlayerEq = root.children.any {
                    it["android:id"] == "@+id/yt_pulse_player_eq_button"
                }

                // The CC button is inflated from a separate layout at runtime, so it
                // cannot be used as a direct-child prerequisite here. Anchor PULSE
                // directly to the native gear in this RelativeLayout instead.
                if (hasGear && !hasPlayerEq) {
                    root.appendChild(createElement("app.ytpulse.extension.PulsePlayerButton").apply {
                        this["android:id"] = "@+id/yt_pulse_player_eq_button"
                        this["android:layout_width"] = "@dimen/controls_overlay_action_button_size"
                        this["android:layout_height"] = "@dimen/controls_overlay_action_button_size"
                        this["android:layout_alignTop"] = "@id/player_overflow_button"
                        this["android:layout_alignBottom"] = "@id/player_overflow_button"
                        this["android:layout_toStartOf"] = "@id/player_overflow_button"
                        this["android:layout_marginEnd"] = "4.0dip"
                        this["android:background"] = "@android:color/transparent"
                        this["android:contentDescription"] = "PULSE Equalizer"
                    })
                }

                if (hasGear && !alreadyAdded) {
                    root.appendChild(createElement("app.ytpulse.extension.PulseOverflowProxy").apply {
                        this["android:id"] = "@+id/yt_pulse_overflow_proxy"
                        this["android:layout_width"] = "@dimen/controls_overlay_action_button_size"
                        this["android:layout_height"] = "@dimen/controls_overlay_action_button_size"
                        this["android:layout_alignTop"] = "@id/player_overflow_button"
                        this["android:layout_alignBottom"] = "@id/player_overflow_button"
                        this["android:layout_alignStart"] = "@id/player_overflow_button"
                        this["android:layout_alignEnd"] = "@id/player_overflow_button"
                        this["android:background"] = "@android:color/transparent"
                        this["android:clickable"] = "true"
                        this["android:focusable"] = "false"
                        this["android:importantForAccessibility"] = "no"
                    })
                    proxyCount++
                }
            }
        }
        log.info("Added transparent PULSE tap proxy over the native YouTube player settings gear in $proxyCount layout(s).")

    }
}
