// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.build

import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.kotlin.dsl.assign
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinBaseExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion
import org.jetbrains.kotlin.gradle.plugin.KotlinBasePlugin
import org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile

internal val javaTarget = JavaVersion.VERSION_17

internal fun Project.configureKotlin() {
    dependencyLocking.lockAllConfigurations()
    alignAndroidxWithSourceTree()
    buildVersions.librariesBuiltFromTreeSources.forEach { dependencies.constraints.add("implementation", it) }
    plugins.withType<KotlinBasePlugin> {
        extensions.configure<KotlinBaseExtension> { coreLibrariesVersion = buildVersions.kotlinStdlib }
    }
    tasks.withType<KotlinJvmCompile>().configureEach {
        compilerOptions {
            allWarningsAsErrors = true
            languageVersion = KotlinVersion.KOTLIN_2_2
            apiVersion = KotlinVersion.KOTLIN_2_2
            jvmTarget = JvmTarget.fromTarget(javaTarget.toString())
            freeCompilerArgs.add("-Xconsistent-data-class-copy-visibility")
        }
    }
    tasks.withType<JavaCompile>().configureEach {
        sourceCompatibility = javaTarget.toString()
        targetCompatibility = javaTarget.toString()
    }
}

class JvmLibraryPlugin : Plugin<Project> {
    override fun apply(project: Project) = with(project) {
        pluginManager.apply("org.jetbrains.kotlin.jvm")
        configureKotlin()
    }
}
