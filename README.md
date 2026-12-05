# YT PULSE Patches

Custom ReVanced patches for the **YT PULSE** project.

This repository follows the official ReVanced Patches Gradle template and is built in GitHub Actions. No local Android Studio installation is required.

## Current status

- [x] ReVanced patch project scaffold
- [x] Initial no-op patch for the YouTube package
- [ ] YouTube player/audio integration
- [ ] PULSE Engine integration
- [ ] Playback and background-control patches

The initial patch is a build-test scaffold only. It does not modify YouTube playback, audio, ads, or user-interface behavior.

## Build

GitHub Actions builds an Android-compatible ReVanced patch bundle (.rvp) when code is pushed to main, or when the workflow is started manually.

Open Actions → Build YT PULSE patches and download the YT-PULSE-PATCHES artifact from a successful run.

## Project relationship

- Android application: https://github.com/hevesitibor93-gif/YT-PULSE
- Patch project: https://github.com/hevesitibor93-gif/YT-PULSE-PATCHES

## License

GNU General Public License v3.0 (GPL-3.0), inherited from the ReVanced Patches template.
