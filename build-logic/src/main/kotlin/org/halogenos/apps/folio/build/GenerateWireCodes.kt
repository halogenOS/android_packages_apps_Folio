// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.build

import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.halogenos.apps.folio.build.codes.Language
import org.halogenos.apps.folio.build.codes.writeWireCodes

abstract class GenerateWireCodes : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val definitions: ConfigurableFileCollection

    @get:OutputDirectory abstract val kotlinDirectory: DirectoryProperty
    @get:OutputDirectory abstract val rustDirectory: DirectoryProperty

    @TaskAction
    fun generate() {
        val files = definitions.files.sorted().map { it.toPath() }
        writeWireCodes(Language.Kotlin, files, kotlinDirectory.get().asFile.toPath())
        writeWireCodes(Language.Rust, files, rustDirectory.get().asFile.toPath())
    }
}
