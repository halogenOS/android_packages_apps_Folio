<!--
SPDX-FileCopyrightText: The halogenOS Project
SPDX-License-Identifier: Apache-2.0
-->

# Folio

Gallery app for Android. Soong builds it in the ROM tree. Gradle builds it for local testing against the Android source
tree that `ANDROID_BUILD_TOP` names, and the flake checks the Rust crate and the repository rules:

    ANDROID_BUILD_TOP=<Android source tree> nix develop -c gradle assembleDebug check
    nix flake check

The icons are Lucide icons, converted into vector drawables at build time from the names in `ui/icons.properties`.
Soong reads them from `external/lucide-icons` of the Android source tree. Gradle reads them from the Lucide source
that the dev shell names in `LUCIDE_ICONS`.

The video fixtures of the tests (frame index in brightness blocks, B-frames, key frames at frames 0 and 60, 30 then
15 fps, a rotated copy and a copy with audio) are the output of the Gradle task `:fixtures:generateClips`, which drives
ffmpeg from the dev shell and writes them to `fixtures/build/clips`.
