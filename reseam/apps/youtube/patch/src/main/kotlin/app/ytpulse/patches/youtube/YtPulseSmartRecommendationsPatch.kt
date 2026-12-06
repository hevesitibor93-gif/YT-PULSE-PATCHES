package app.ytpulse.patches.youtube

import app.morphe.patches.shared.morpheOrderPatch
import app.morphe.patches.youtube.feed.components.feedComponentsPatch
import app.morphe.patches.youtube.utils.extension.sharedExtensionPatch
import app.morphe.patches.youtube.utils.litho.lithoFilterPatch
import app.morphe.patches.youtube.video.information.videoInformationPatch
import app.reseam.patch.after
import app.reseam.patch.before
import app.reseam.patch.dex.Opcode
import app.reseam.patch.dex.opcode
import app.reseam.patch.method
import app.reseam.patch.point
import app.reseam.patch.patch
import app.ytpulse.extension.bindings.PulseSmartRecommendations

/**
 * Reuses Anddea's established player-time callback and Litho filter pipeline.
 * The time hook only forwards the current media position; the extension independently
 * verifies that playback is active before accumulating watch time.
 */
private val pulseMainActivityOnCreateFingerprint = method("YT PULSE main activity onCreate") {
    returns("V")
    params("Landroid/os/Bundle;")
    strings("PostCreateCalledKey")
    custom {
        info.definingClass.endsWith("Activity;") && info.name == "onCreate"
    }
}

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

        // Install before YouTube builds the first Home Litho feed components.
        pulseMainActivityOnCreateFingerprint.before {
            call(PulseSmartRecommendations.installFilter)
        }
    }
}
