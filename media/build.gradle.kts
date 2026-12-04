// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

import org.halogenos.apps.folio.build.associateWith

plugins {
    id("folio.android-library")
    id("folio.clip-assets")
}

android {
    defaultConfig.testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
}

associateWith(":media-model")

dependencies {
    api(project(":core"))
    api(project(":dsp"))
    api(project(":edit"))
    api(project(":gpu"))
    api(libs.kotlinx.coroutines.core)
    implementation(project(":logging"))
    testImplementation(libs.junit)
    androidTestImplementation(project(":fixtures"))
    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.test.runner)
    androidTestImplementation(libs.test.junit)
}
