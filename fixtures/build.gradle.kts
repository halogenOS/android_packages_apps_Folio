// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

import org.halogenos.apps.folio.build.CLIP_USAGE

plugins {
    id("folio.jvm-library")
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
}

abstract class GenerateClips : JavaExec() {
    @get:OutputDirectory abstract val clips: DirectoryProperty
}

val generateClips = tasks.register<GenerateClips>("generateClips") {
    clips = layout.buildDirectory.dir("clips")
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass = "org.halogenos.apps.folio.fixtures.GenerateFixturesKt"
    argumentProviders += CommandLineArgumentProvider { listOf(clips.get().asFile.path) }
}

configurations.consumable("clips") {
    attributes.attribute(Usage.USAGE_ATTRIBUTE, objects.named<Usage>(CLIP_USAGE))
    outgoing.artifact(generateClips.flatMap { it.clips })
}
