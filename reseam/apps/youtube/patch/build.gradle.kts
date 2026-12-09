reseam {
    // Import Anddea RVX patch metadata and generated patch references.
    // RVX remains a separate bundle and is never copied into or modified by YT PULSE.
    bundle(
        index = "https://github.com/anddea/revanced-patches/releases/download/v5.0.0-dev.2/patches.json",
        version = "5.0.0-dev.2",
    )
}

reseamStrings { objectName = "app.ytpulse.patches.youtube.YoutubePatchStrings" }

dependencies {
    api(project(":apps:youtube:settings"))
    reseamExtensions(project(":apps:youtube:extensions:pulse-audio"))
}
