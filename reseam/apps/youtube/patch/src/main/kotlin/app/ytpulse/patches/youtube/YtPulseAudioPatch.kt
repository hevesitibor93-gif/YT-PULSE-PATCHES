package app.ytpulse.patches.youtube

import app.reseam.patch.Type
import app.reseam.patch.after
import app.reseam.patch.dex.Opcode
import app.reseam.patch.klass
import app.reseam.patch.method
import app.reseam.patch.patch
import app.reseam.patch.point
import app.reseam.patch.redirectTo
import app.reseam.patch.settings.Reseam
import app.reseam.patch.settings.section
import app.reseam.patch.settings.settingsHost
import app.reseam.patch.XmlElement
import app.reseam.patch.settings.opensSettings
import app.ytpulse.extension.bindings.PulseAudioSession
import app.ytpulse.settings.PulseSettings
import app.ytpulse.settings.PulseStrings

private const val ORIGINAL_PACKAGE = "com.google.android.youtube"

/** Reseam settings host for the YT PULSE Control Center. */
private val ytPulseSettingsHost = settingsHost("youtube") {
    compatibleWith(ORIGINAL_PACKAGE)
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

        // AndroidX Preference launches intent rows through Context.startActivity.
        // Route only marked Reseam settings intents to the in-app settings runtime.
        preferencePerformClick.point { invokeVirtual { name("startActivity") } }
            .redirectTo(Reseam.startActivity)
    }
}

private val preferencePerformClick = method("YT PULSE preferencePerformClick") {
    inClass(klass("androidx.preference.Preference"))
    params()
    returns(Type.Void)
    calls { owner("android.content.Context"); name("startActivity") }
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

/** Connects the PULSE audio-effects engine to every newly created player session. */
val ytPulseAudioPatch = patch("YT PULSE Audio Engine") {
    description("Adds the YT PULSE Control Center and applies its EQ, bass and output controls to YouTube playback.")
    compatibleWith(ORIGINAL_PACKAGE)
    dependsOn(ytPulseSettingsHost)

    execute {
        audioTrackSessionIdPoint.captureAs("audioSessionId").after {
            PulseAudioSession.onAudioSessionId(capture("audioSessionId"))
        }
    }
}
