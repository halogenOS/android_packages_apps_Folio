// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

plugins {
    id("folio.android-library")
}

dependencies {
    api(project(":inspection-model"))
    api(project(":media"))
    implementation(project(":logging"))
}
