// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

import org.halogenos.apps.folio.build.associateWith

plugins {
    id("folio.android-library")
    alias(libs.plugins.kotlin.serialization)
}

android {
    defaultConfig.testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
}

associateWith(":engine-model")

dependencies {
    api(project(":core"))
    api(project(":edit"))
    api(project(":dsp"))
    api(project(":media"))
    api(project(":gpu"))
    api(project(":inspection"))
    api(project(":store"))
    api(libs.kotlinx.coroutines.core)
    implementation(libs.exifinterface)
    implementation(libs.kotlinx.serialization.json)
    implementation(project(":logging"))
    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.test.runner)
    androidTestImplementation(libs.test.junit)
}
