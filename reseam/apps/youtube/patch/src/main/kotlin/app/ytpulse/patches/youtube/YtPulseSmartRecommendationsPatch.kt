package app.ytpulse.patches.youtube

import app.morphe.patches.shared.morpheOrderPatch
import app.morphe.patches.youtube.feed.components.feedComponentsPatch
import app.morphe.patches.youtube.utils.extension.sharedExtensionPatch
import app.morphe.patches.youtube.utils.litho.lithoFilterPatch
import app.morphe.patches.youtube.video.information.videoInformationPatch
import app.reseam.patch.after
import app.reseam.patch.dex.Opcode
import app.reseam.patch.method
import app.reseam.patch.patch
import app.reseam.patch.point
import app.ytpulse.extension.bindings.PulseSmartRecommendations

/**
 * Reuses Anddea's established player-time callback and Litho filter pipeline.
 * The time hook only forwards the current media position; the extension independently
 * verifies that playback is active before accumulating watch time.
 */
private val pulsePlayerTimeUpdateFingerprint = method("YT PULSE player time update") {
    opcodeSequence(Opcode.INVOKE_DIRECT_RANGE, Opcode.IGET_OBJECT)
    stringsStartingWith("Media progress reported outside media playback: ")
}

private val pulsePlayerTimeUpdateConstructor = pulsePlayerTimeUpdateFingerprint.point {
    opcode(Opcode.INVOKE_DIRECT_RANGE)
    then { opcode(Opcode.IGET_OBJECT) }
}.previous { opcode(Opcode.INVOKE_DIRECT_RANGE) }
    .callee()
    .point { invokeDirect { name("<init>") } }

private const val PULSE_SMART_FILTER_DESCRIPTOR =
    "Lapp/ytpulse/extension/PulseSmartRecommendationsFilter;"

val ytPulseSmartRecommendationsPatch = patch(YoutubePatchStrings.ytPulseSmartRecommendations) {
    description(YoutubePatchStrings.ytPulseSmartRecommendationsDescription)
    compatibleWith("com.google.android.youtube")
    dependsOn(
        morpheOrderPatch,
        sharedExtensionPatch,
        videoInformationPatch,
        feedComponentsPatch,
        lithoFilterPatch,
    )

    execute {
        pulsePlayerTimeUpdateConstructor.after {
            call(PulseSmartRecommendations.onVideoTime, param(0))
        }

        // Register in Anddea's shared Litho filter run-list. The helper is public on the JVM
        // but Kotlin module-internal to the imported RVX patch module, so call its exact JVM API.
        val registrar = Class.forName("app.morphe.patches.shared.litho.LithoFilterPatchKt")
        registrar.getMethod("addLithoFilter", String::class.java)
            .invoke(null, PULSE_SMART_FILTER_DESCRIPTOR)
    }
}
