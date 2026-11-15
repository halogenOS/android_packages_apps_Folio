// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Folio"

include(
    ":core",
    ":edit",
    ":fixtures",
    ":dsp-model",
    ":gpu-model",
    ":inspection-model",
    ":media-model",
    ":engine-model",
    ":ui",
    ":dsp",
    ":logging",
    ":store",
    ":feature-library",
    ":media",
    ":inspection",
    ":gpu",
    ":gpu-testing",
    ":engine",
    ":feature-viewer",
    ":feature-photo-editor",
    ":feature-video-editor",
    ":app",
    ":editor-test-contract",
    ":editor-test-client",
)
