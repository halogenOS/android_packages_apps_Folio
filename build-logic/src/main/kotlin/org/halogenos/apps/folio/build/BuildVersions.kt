// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.build

import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.provider.Provider
import org.gradle.kotlin.dsl.getByType

internal class BuildVersions(private val catalog: VersionCatalog) {
    val minSdk: Int get() = number("min-sdk")
    val compileSdk: Int get() = number("compile-sdk")
    val buildTools: String get() = text("build-tools")
    val ndk: String get() = text("ndk")
    val kotlinStdlib: String get() = text("kotlin-stdlib")
    val librariesBuiltFromTreeSources: List<Provider<MinimalExternalModuleDependency>>
        get() = listOf(
            "kotlinx-coroutines-core",
            "kotlinx-serialization-core",
            "kotlinx-serialization-json",
        ).map(::library)

    private fun number(name: String): Int =
        text(name).toIntOrNull() ?: throw GradleException("The catalog version $name is not a whole number")

    private fun library(name: String): Provider<MinimalExternalModuleDependency> =
        catalog.findLibrary(name).orElseThrow { GradleException("The version catalog has no library $name") }

    private fun text(name: String): String =
        catalog.findVersion(name).orElseThrow { GradleException("The version catalog has no version $name") }
            .requiredVersion
}

internal val Project.buildVersions: BuildVersions
    get() = BuildVersions(extensions.getByType<VersionCatalogsExtension>().named("libs"))
