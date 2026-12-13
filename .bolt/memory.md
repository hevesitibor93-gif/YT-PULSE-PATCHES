# Project memory

## Product intent & audience

- Project: **YT PULSE** – patched YouTube Android app build (ReVanced-style port), targeting Hungarian-speaking users.
- Base versions in play: stable build **20.05.46**, port target **21.45.90**.
- Workflow: patches are developed/verified locally; final full APK assembly + signing happens in GitHub Actions (workflow: „Build YT PULSE 21.45.90 APK") because the original YouTube APK and final signing keys (GitHub secrets) are only available there.

## Brand personality & voice

- Hungarian-language UI throughout, terms translated precisely (e.g. „PULSE hangmotor", „Natív mélyhang (0–24 dB)", „Natív 31,5 Hz").
- Brand name PULSE; dialog branding: „PULSE NATÍV DSP / ANDROID HANG".

## Visual design & UX direction

- Neon theme: dark background, orange for bass („MÉLYHANG"), green for stereo width („TÉRSZÉLESSÉG").
- Band-color spectrum in equalizer dialog carried over from stable 20.05.46 build.
- Equalizer dialog layout: toggles „Natív DSP", sliders for bass and stereo width with labels + percentage/values.

## Decisions, constraints & rationale

- Ported from stable 20.05.46 into the 21.45.90 port:
  - Native stereo-width slider in equalizer dialog (0–200%, default 100%), mid/side stereo processing in the audio engine; active only in native DSP mode.
  - Hungarian-labeled equalizer dialog and more precise Hungarian setting names.
- Kept 21.45.90-native features: harmonic audio enhancement, smart recommendations, DSP diagnostics.
- Local builds produce a signed bundle only with a locally generated test signing key (kept locally, never stored in repo/memory); release signing uses GitHub secrets.
- Three PULSE patches verified: build compiles and signs successfully.

## Open questions & assumptions

- Assumed the GitHub Actions workflow picks up the newly patched code on next run — confirm the produced APK contains the ported features.
- Exact release key management beyond GitHub secrets is unknown.