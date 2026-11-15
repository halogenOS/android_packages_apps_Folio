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

associateWith(":gpu-model")

dependencies {
    api(project(":edit"))
    api(libs.kotlinx.coroutines.core)
    implementation(project(":logging"))
    androidTestImplementation(project(":dsp"))
    androidTestImplementation(project(":fixtures"))
    androidTestImplementation(project(":gpu-testing"))
    androidTestImplementation(project(":media"))
    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.test.runner)
    androidTestImplementation(libs.test.junit)
}
