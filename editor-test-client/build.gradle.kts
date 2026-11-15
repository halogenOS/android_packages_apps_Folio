// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

plugins {
    id("folio.android-application")
}

android {
    defaultConfig {
        applicationId = namespace
        versionCode = 1
        versionName = "1"
    }
}

dependencies {
    implementation(project(":editor-test-contract"))
    implementation(libs.kotlinx.coroutines.core)
}
