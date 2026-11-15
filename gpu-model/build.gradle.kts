// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

plugins {
    id("folio.jvm-library")
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    api(project(":edit"))
    api(libs.kotlinx.coroutines.core)
    testImplementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
}
