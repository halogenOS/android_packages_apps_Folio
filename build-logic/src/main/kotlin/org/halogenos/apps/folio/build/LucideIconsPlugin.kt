// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.build

import com.android.build.api.variant.AndroidComponentsExtension
import java.io.File
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.kotlin.dsl.assign
import org.gradle.kotlin.dsl.getByName
import org.gradle.kotlin.dsl.register
import org.halogenos.apps.folio.build.icons.writeIconDrawables

private const val LUCIDE_SOURCE_VARIABLE = "LUCIDE_ICONS"

abstract class GenerateIconDrawables : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val choices: RegularFileProperty

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val icons: ConfigurableFileCollection

    @get:OutputDirectory abstract val resDirectory: DirectoryProperty

    @TaskAction
    fun generate() = writeIconDrawables(
        choices = choices.get().asFile.toPath(),
        icons = icons.files.map(File::toPath),
        resDirectory = resDirectory.get().asFile.apply { deleteRecursively() }.toPath(),
    )
}

class LucideIconsPlugin : Plugin<Project> {
    override fun apply(project: Project) = with(project) {
        val lucide = providers.environmentVariable(LUCIDE_SOURCE_VARIABLE).orNull?.let(::File)
            ?: throw GradleException("Set $LUCIDE_SOURCE_VARIABLE to the Lucide source the icons are drawn from")
        val drawables = tasks.register<GenerateIconDrawables>("generateIconDrawables") {
            choices = layout.projectDirectory.file("icons.properties")
            icons.from(fileTree(lucide.resolve("icons")) { include("*.svg") })
            resDirectory = layout.buildDirectory.dir("generated/iconDrawables")
        }
        extensions.getByName<AndroidComponentsExtension<*, *, *>>("androidComponents").onVariants { variant ->
            variant.sources.res?.addGeneratedSourceDirectory(drawables, GenerateIconDrawables::resDirectory)
        }
        shipLicense("lucide", lucide.resolve("LICENSE"))
    }
}
