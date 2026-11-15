// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

plugins {
    id("folio.android-library")
    id("folio.lucide-icons")
    alias(libs.plugins.kotlin.compose)
}

android {
    buildFeatures.compose = true
}

dependencies {
    api(project(":edit"))
    api(project(":inspection"))
    api(libs.compose.runtime)
    api(libs.compose.ui)
    api(libs.compose.foundation)
    api(libs.material3)
    testImplementation(libs.junit)
}
