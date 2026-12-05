package app.ytpulse.patches.youtube

import app.reseam.patch.patch

private const val ORIGINAL_PACKAGE = "com.google.android.youtube"
private const val PULSE_PACKAGE = "com.ytpulse.youtube"
private const val PULSE_LABEL = "YT PULSE"

/**
 * Renames the app package and launcher label.
 *
 * The package and resource-table package are updated for every APK component
 * so split APK sets remain internally consistent.
 */
val ytPulseBrandingPatch = patch("YT PULSE app name") {
    description("Changes the YouTube app label and package name to YT PULSE.")
    compatibleWith(ORIGINAL_PACKAGE)

    execute {
        val componentNames = manifest.components()
        if (componentNames.isEmpty()) {
            error("The YouTube APK did not expose any manifest components.")
        }

        for (componentName in componentNames) {
            manifest.component(componentName).edit {
                root["package"] = PULSE_PACKAGE

                // Some configuration splits have no application element.
                findByTag("application").firstOrNull()?.let { application ->
                    application["android:label"] = PULSE_LABEL
                }

                // Rewrite only package-bearing manifest attributes. Class names are
                // deliberately left untouched because the original DEX classes remain.
                val packageAttributes = listOf(
                    "android:authorities",
                    "android:permission",
                    "android:readPermission",
                    "android:writePermission",
                    "android:taskAffinity",
                    "android:process",
                )
                val relevantTags = listOf(
                    "application",
                    "provider",
                    "activity",
                    "activity-alias",
                    "service",
                    "receiver",
                    "permission",
                    "permission-group",
                    "permission-tree",
                    "uses-permission",
                    "uses-permission-sdk-23",
                )

                for (tag in relevantTags) {
                    for (element in findByTag(tag)) {
                        for (attribute in packageAttributes) {
                            val value = element[attribute]
                            if (value != null && value.contains(ORIGINAL_PACKAGE)) {
                                element[attribute] = value.replace(ORIGINAL_PACKAGE, PULSE_PACKAGE)
                            }
                        }
                    }
                }
            }

            // Android's resource-name lookups use this package as well.
            resources.component(componentName).setPackageName(PULSE_PACKAGE)
        }

        log.info("Updated package, label, manifest package references, and resource package across ${componentNames.size} APK component(s).")
    }
}
