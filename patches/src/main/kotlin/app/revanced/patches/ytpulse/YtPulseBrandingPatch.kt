package app.revanced.patches.ytpulse

import app.revanced.patcher.patch.PatchException
import app.revanced.patcher.patch.resourcePatch
import org.w3c.dom.Element

/**
 * Changes the Android launcher label to YT PULSE.
 *
 * The YouTube package name and Google sign-in integration remain unchanged.
 */
@Suppress("unused")
val ytPulseBrandingPatch = resourcePatch(
    name = "YT PULSE app name",
    description = "Changes the Android app label to YT PULSE.",
) {
    compatibleWith("com.google.android.youtube"("20.05.46"))

    apply {
        document("AndroidManifest.xml").use { manifest ->
            val application = manifest.getElementsByTagName("application").item(0)
                as? Element
                ?: throw PatchException("Could not find the application element in AndroidManifest.xml")

            application.setAttributeNS(
                "http://schemas.android.com/apk/res/android",
                "android:label",
                "YT PULSE",
            )
        }
    }
}
