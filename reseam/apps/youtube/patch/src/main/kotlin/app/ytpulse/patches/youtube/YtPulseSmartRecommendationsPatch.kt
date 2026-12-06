package app.ytpulse.patches.youtube

import app.morphe.patches.shared.morpheOrderPatch
import app.morphe.patches.youtube.feed.components.feedComponentsPatch
import app.morphe.patches.youtube.utils.extension.sharedExtensionPatch
import app.morphe.patches.youtube.utils.litho.lithoFilterPatch
import app.morphe.patches.youtube.video.information.videoInformationPatch
import app.morphe.patches.youtube.utils.proto.elementProtoParserHookPatch
import app.reseam.patch.after
import app.reseam.patch.before
import app.reseam.patch.dex.AccessFlags
import app.reseam.patch.dex.Opcode
import app.reseam.patch.dex.methodRef
import app.reseam.patch.dex.opcode
import app.reseam.patch.dex.parameterTypes
import app.reseam.patch.dex.typeRef
import app.reseam.patch.classTarget
import app.reseam.patch.method
import app.reseam.patch.patch
import app.reseam.patch.point
import app.ytpulse.extension.bindings.PulseSmartRecommendations

/** Mirrors Anddea's stable 20.05+ element-protobuf parser fingerprint. */
private val pulseProtoStuffReflectionFingerprint = method("YT PULSE proto reflection fingerprint") {
    flags(AccessFlags.PRIVATE or AccessFlags.STATIC)
    params()
    returns("Ljava/lang/reflect/Field;")
    strings("buf")
    calls { name("getDeclaredField") }
    calls { name("setAccessible") }
    custom {
        info.accessFlags.toInt() == (AccessFlags.PRIVATE or AccessFlags.STATIC) &&
                instructions.any { it.opcode == Opcode.INVOKE_VIRTUAL && it.methodRef?.name == "getDeclaredField" } &&
                instructions.any { it.opcode == Opcode.INVOKE_VIRTUAL && it.methodRef?.name == "setAccessible" }
    }
}

private val pulseNewElementProtoParserFingerprint = method("YT PULSE element proto parser") {
    inClass(classTarget("YT PULSE proto reflection class") {
        pulseProtoStuffReflectionFingerprint.method.classDef
    })
    paramCount(1)
    returns("[B")
    flags(AccessFlags.STATIC)
    opcode(Opcode.CHECK_CAST)
    custom {
        parameterTypes[0].startsWith("L") &&
                instructions.any { it.opcode == Opcode.CHECK_CAST && it.typeRef == "[B" }
    }
}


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

val ytPulseSmartRecommendationsPatch = patch(YoutubePatchStrings.ytPulseSmartRecommendations) {
    description(YoutubePatchStrings.ytPulseSmartRecommendationsDescription)
    compatibleWith("com.google.android.youtube")
    dependsOn(
        morpheOrderPatch,
        sharedExtensionPatch,
        videoInformationPatch,
        feedComponentsPatch,
        lithoFilterPatch,
        elementProtoParserHookPatch,
    )

    execute {
        pulsePlayerTimeUpdateConstructor.after {
            call(PulseSmartRecommendations.onVideoTime, param(0))
        }

        // Install after the protobuf element is parsed but before Litho creates its component.
        pulseNewElementProtoParserFingerprint.before {
            call(PulseSmartRecommendations.installFilter)
        }
    }
}
