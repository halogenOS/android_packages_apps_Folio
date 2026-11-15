// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.build

import com.android.build.api.variant.LibraryAndroidComponentsExtension
import org.gradle.api.DefaultTask
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.attributes.Usage
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.kotlin.dsl.assign
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.named
import org.gradle.kotlin.dsl.register

const val CLIP_USAGE = "folio-clips"

abstract class ClipAssets : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val clips: ConfigurableFileCollection

    @get:OutputDirectory abstract val assets: DirectoryProperty

    @TaskAction
    fun copy() {
        clips.asFileTree.forEach { it.copyTo(assets.file(it.name).get().asFile, overwrite = true) }
    }
}

class ClipAssetsPlugin : Plugin<Project> {
    override fun apply(project: Project) = with(project) {
        val clipScope = configurations.dependencyScope("clips")
        val clipFiles = configurations.resolvable("clipFiles") {
            extendsFrom(clipScope.get())
            attributes.attribute(Usage.USAGE_ATTRIBUTE, objects.named<Usage>(CLIP_USAGE))
        }
        dependencies.add(clipScope.name, dependencies.project(mapOf("path" to ":fixtures")))
        val clipAssets = tasks.register<ClipAssets>("clipAssets") {
            clips.from(clipFiles)
            assets = layout.buildDirectory.dir("generated/clipAssets")
        }
        pluginManager.withPlugin("com.android.library") {
            extensions.getByType<LibraryAndroidComponentsExtension>().onVariants { variant ->
                variant.deviceTests.values.forEach { test ->
                    test.sources.assets?.addGeneratedSourceDirectory(clipAssets, ClipAssets::assets)
                }
            }
        }
    }
}
