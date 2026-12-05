group = "com.ytpulse"

kotlin {
    compilerOptions {
        freeCompilerArgs.addAll(
            "-Xexplicit-backing-fields",
            "-Xcontext-parameters"
        )
    }
}

patches {
    about {
        name = "YT PULSE Patches"
        description = "Custom ReVanced patches for the YT PULSE project."
        source = "https://github.com/hevesitibor93-gif/YT-PULSE-PATCHES"
        author = "YT PULSE"
        contact = "https://github.com/hevesitibor93-gif"
        website = "https://github.com/hevesitibor93-gif/YT-PULSE"
        license = "GNU General Public License v3.0"
    }
}
