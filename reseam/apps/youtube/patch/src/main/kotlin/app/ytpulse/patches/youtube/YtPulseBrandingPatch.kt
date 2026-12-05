package app.ytpulse.patches.youtube

import app.reseam.patch.patch

private const val ORIGINAL_PACKAGE = "com.google.android.youtube"
private const val PULSE_LABEL = "YT PULSE"

/**
 * Adds the YT PULSE launcher label without replacing RVX's package-cloning
 * logic. GmsCore support remains responsible for the cloned package name.
 */
val ytPulseBrandingPatch = patch(YoutubePatchStrings.ytPulseAppName) {
    description(YoutubePatchStrings.ytPulseAppNameDescription)
    compatibleWith(ORIGINAL_PACKAGE)

    execute {
        val componentNames = manifest.components()
        if (componentNames.isEmpty()) {
            error("The YouTube APK did not expose any manifest components.")
        }

        var updated = 0
        for (componentName in componentNames) {
            manifest.component(componentName).edit {
                findByTag("application").firstOrNull()?.let { application ->
                    application["android:label"] = PULSE_LABEL
                    updated++
                }
            }
        }

        if (updated == 0) {
            error("No application manifest element was found for the YT PULSE label.")
        }

        log.info("Applied YT PULSE launcher label to $updated APK component(s); package cloning is left to RVX GmsCore support.")
    }
}
