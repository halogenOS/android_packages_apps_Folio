// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.build

import java.io.File
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.plugins.BasePlugin
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.kotlin.dsl.assign
import org.gradle.kotlin.dsl.register
import org.gradle.language.base.plugins.LifecycleBasePlugin
import org.halogenos.apps.folio.build.rules.RepositoryFile
import org.halogenos.apps.folio.build.rules.checkRepository
import org.halogenos.apps.folio.build.rules.describe

abstract class CheckRepositoryRules : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val repositoryFiles: ConfigurableFileCollection

    @get:Internal abstract val repositoryRoot: DirectoryProperty

    @TaskAction
    fun check() {
        val root = repositoryRoot.get().asFile
        val files = repositoryFiles.files.sorted().map { RepositoryFile(it.relativeTo(root).toPath(), it.readLines()) }
        val violations = checkRepository(files)
        if (violations.isNotEmpty()) throw GradleException(violations.joinToString("\n") { it.describe() })
    }
}

class RepositoryRulesPlugin : Plugin<Project> {
    override fun apply(project: Project) = with(project) {
        pluginManager.apply(BasePlugin::class.java)
        val root = rootDir
        val repositoryFiles = providers.exec {
            workingDir(root)
            commandLine("git", "ls-files", "-z", "--cached", "--others", "--exclude-standard")
        }.standardOutput.asText.map { listing ->
            listing.split('\u0000').filter(String::isNotEmpty).map(root::resolve).filter(File::isFile)
        }
        val rules = tasks.register<CheckRepositoryRules>("checkRepositoryRules") {
            this.repositoryFiles.from(repositoryFiles)
            repositoryRoot = layout.projectDirectory
        }
        tasks.named(LifecycleBasePlugin.CHECK_TASK_NAME).configure { dependsOn(rules) }
    }
}
