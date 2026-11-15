// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

plugins {
    id("folio.android-library")
    alias(libs.plugins.kotlin.compose)
    id("folio.clip-assets")
}

android {
    buildFeatures.compose = true
    defaultConfig.testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
}

dependencies {
    api(project(":ui"))
    api(project(":store"))
    implementation(project(":inspection"))
    implementation(project(":logging"))
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    androidTestImplementation(project(":fixtures"))
    androidTestImplementation(libs.exifinterface)
    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.test.runner)
    androidTestImplementation(libs.test.junit)
    androidTestImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}
