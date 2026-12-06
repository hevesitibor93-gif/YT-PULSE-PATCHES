package app.ytpulse.patches.youtube

import app.reseam.patch.patch

private const val ORIGINAL_PACKAGE = "com.google.android.youtube"
private const val PULSE_LABEL = "YT PULSE"

/**
 * Sets the YT PULSE launcher label and actual launcher artwork.
 * The settings host installs the drawable before this manifest edit runs.
 * GmsCore support remains responsible for the cloned package name.
 */
val ytPulseBrandingPatch = patch(YoutubePatchStrings.ytPulseAppName) {
    description(YoutubePatchStrings.ytPulseAppNameDescription)
    compatibleWith(ORIGINAL_PACKAGE)
    dependsOn(ytPulseSettingsHost)

    execute {
        // Register the PNG in the target APK resource table before the manifest references it.
        val launcherIconId = resources.addFile(
            "drawable",
            "yt_pulse_launcher",
            "res/yt_pulse_launcher.png",
            LauncherIconData.bytes,
        )
        log.info("Registered YT PULSE neon launcher drawable as resource 0x${launcherIconId.toString(16)}.")

        val componentNames = manifest.components()
        if (componentNames.isEmpty()) {
            error("The YouTube APK did not expose any manifest components.")
        }

        var updated = 0
        for (componentName in componentNames) {
            manifest.component(componentName).edit {
                findByTag("application").firstOrNull()?.let { application ->
                    application["android:label"] = PULSE_LABEL
                    application["android:icon"] = "@drawable/yt_pulse_launcher"
                    updated++
                }
                // The launcher activity or activity-alias can override the application icon.
                findByTag("activity").forEach { activity ->
                    activity["android:icon"] = "@drawable/yt_pulse_launcher"
                }
                findByTag("activity-alias").forEach { alias ->
                    alias["android:icon"] = "@drawable/yt_pulse_launcher"
                }
            }
        }

        if (updated == 0) {
            error("No application manifest element was found for the YT PULSE label and icon.")
        }

        log.info("Applied YT PULSE launcher label and custom neon icon to $updated APK component(s); drawable is provided by ytPulseSettingsHost.")
    }
}
