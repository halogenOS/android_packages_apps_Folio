// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

plugins {
    id("folio.jvm-library")
}

dependencies {
    api(project(":core"))
    testImplementation(libs.junit)
}
