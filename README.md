# YT PULSE Patches

Custom ReVanced patches for the **YT PULSE** project.

This repository follows the official ReVanced Patches Gradle template and is built in GitHub Actions. No local Android Studio installation is required.

## Current status

- [x] ReVanced patch project scaffold
- [x] Android launcher label patch (YT PULSE)
- [ ] Custom launcher icon and in-app branding
- [ ] YouTube player/audio integration
- [ ] PULSE Engine integration
- [ ] Playback and background-control patches

The branding patch changes only the Android application label. It deliberately keeps the original YouTube package name, so Google sign-in and app identity are not changed by this patch. It currently declares compatibility with YouTube 20.40.45.

## Build

GitHub Actions builds an Android-compatible ReVanced patch bundle (.rvp) when code is pushed to main, or when the workflow is started manually.

Open Actions → Build YT PULSE patches and download the YT-PULSE-PATCHES artifact from a successful run.

## Project relationship

- Android application: https://github.com/hevesitibor93-gif/YT-PULSE
- Patch project: https://github.com/hevesitibor93-gif/YT-PULSE-PATCHES

## License

GNU General Public License v3.0 (GPL-3.0), inherited from the ReVanced Patches template.
