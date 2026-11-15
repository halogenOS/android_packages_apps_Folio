// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.build

import com.android.build.api.dsl.LibraryExtension
import com.android.build.api.variant.LibraryAndroidComponentsExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.assign
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.register

class NativeLibraryPlugin : Plugin<Project> {
    override fun apply(project: Project) = with(project) {
        pluginManager.apply(AndroidLibraryPlugin::class.java)
        val versions = buildVersions
        val android = extensions.getByType<LibraryExtension>()
        android.ndkVersion = versions.ndk
        val androidComponents = extensions.getByType<LibraryAndroidComponentsExtension>()
        val wireCodes = tasks.register<GenerateWireCodes>("generateWireCodes") {
            definitions.from(fileTree("native/codes") { include("*.properties") })
            kotlinDirectory = layout.buildDirectory.dir("generated/wireCodes/kotlin")
            rustDirectory = layout.buildDirectory.dir("generated/wireCodes/rust")
        }
        val cargoBuilds = Abi.entries.map { abi ->
            tasks.register<CargoBuild>("cargoBuild${abi.name}") {
                this.abi = abi
                minSdk = versions.minSdk
                ndkVersion = versions.ndk
                crateDirectory = layout.projectDirectory.dir("native")
                crateFiles.from(crateDirectory)
                generatedSources = wireCodes.flatMap(GenerateWireCodes::rustDirectory)
                ndkDirectory = androidComponents.sdkComponents.ndkDirectory
                targetDirectory = layout.buildDirectory.dir("cargo")
                jniLibsDirectory = layout.buildDirectory.dir("jniLibs/${abi.name}")
            }
        }
        androidComponents.onVariants { variant ->
            variant.sources.kotlin?.addGeneratedSourceDirectory(wireCodes, GenerateWireCodes::kotlinDirectory)
            cargoBuilds.forEach { build ->
                variant.sources.jniLibs?.addGeneratedSourceDirectory(build, CargoBuild::jniLibsDirectory)
            }
        }
    }
}
