package app.ytpulse.patches.youtube

import app.morphe.patches.shared.morpheOrderPatch
import app.morphe.patches.youtube.feed.components.feedComponentsPatch
import app.morphe.patches.youtube.utils.extension.sharedExtensionPatch
import app.morphe.patches.youtube.utils.litho.lithoFilterPatch
import app.morphe.patches.youtube.video.information.videoInformationPatch
import app.reseam.patch.before
import app.reseam.patch.method
import app.reseam.patch.patch
import app.ytpulse.extension.bindings.PulseSmartRecommendations

/**
 * Hooks YouTube 21.45.90's native player progress handler and reuses the
 * established Litho filter pipeline for the local 48-hour repetition guard.
 */
private val pulseMainActivityOnCreateFingerprint = method("YT PULSE main activity onCreate") {
    returns("V")
    params("Landroid/os/Bundle;")
    strings("PostCreateCalledKey")
}

private val pulsePlayerTimeUpdateFingerprint = method("YT PULSE player time update") {
    returns("V")
    params("Lathb;", "J", "J", "J", "J", "Z", "I", "I")
    stringsStartingWith("Media progress reported outside media playback: ")
}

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
        // The first long parameter is the current media position (Lathc.g at the call site).
        pulsePlayerTimeUpdateFingerprint.before {
            call(PulseSmartRecommendations.onVideoTime, param(1))
        }

        // Install before YouTube builds the first Home Litho feed components.
        pulseMainActivityOnCreateFingerprint.before {
            call(PulseSmartRecommendations.installFilter)
        }
    }
}
