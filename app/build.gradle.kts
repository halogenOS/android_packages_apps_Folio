// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

import org.halogenos.apps.folio.build.shipLicense

plugins {
    id("folio.android-application")
    alias(libs.plugins.kotlin.compose)
}

shipLicense("folio", rootProject.file("LICENSE"))

android {
    defaultConfig {
        applicationId = namespace
        versionCode = 1
        versionName = "1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildFeatures.compose = true
    buildTypes.named("release") {
        isMinifyEnabled = true
        isShrinkResources = true
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
    }
}

dependencies {
    implementation(project(":feature-library"))
    implementation(project(":feature-viewer"))
    implementation(project(":feature-photo-editor"))
    implementation(project(":feature-video-editor"))
    implementation(project(":dsp"))
    implementation(project(":engine"))
    implementation(project(":logging"))
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.savedstate)
    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.test.core)
    androidTestImplementation(libs.test.runner)
    androidTestImplementation(libs.test.junit)
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.uiautomator)
    androidTestImplementation(project(":editor-test-contract"))
    debugImplementation(libs.compose.ui.test.manifest)
}
