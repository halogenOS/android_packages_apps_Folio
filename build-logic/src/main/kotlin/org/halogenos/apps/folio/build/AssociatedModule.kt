// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.build

import org.gradle.api.Project
import org.gradle.api.plugins.JavaPlugin
import org.gradle.kotlin.dsl.project
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile

fun Project.associateWith(path: String) {
    dependencies.add(JavaPlugin.API_CONFIGURATION_NAME, dependencies.project(path))
    val associatedDirectory = project(path).projectDir
    tasks.withType<KotlinJvmCompile>().configureEach {
        friendPaths.from(libraries.filter { it.startsWith(associatedDirectory) })
    }
}
