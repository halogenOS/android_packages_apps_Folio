// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.build

import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.CommonExtension
import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.getByType

private fun Project.configureAndroid(android: CommonExtension) {
    val versions = buildVersions
    android.namespace = manifestPackage
    android.compileSdk = versions.compileSdk
    android.buildToolsVersion = versions.buildTools
    android.defaultConfig.minSdk = versions.minSdk
    android.compileOptions.sourceCompatibility = javaTarget
    android.compileOptions.targetCompatibility = javaTarget
    android.lint.warningsAsErrors = true
    android.lint.abortOnError = true
    configureKotlin()
}

class AndroidLibraryPlugin : Plugin<Project> {
    override fun apply(project: Project) = with(project) {
        pluginManager.apply("com.android.library")
        configureAndroid(extensions.getByType<LibraryExtension>())
    }
}

class AndroidApplicationPlugin : Plugin<Project> {
    override fun apply(project: Project) = with(project) {
        pluginManager.apply("com.android.application")
        val android = extensions.getByType<ApplicationExtension>()
        configureAndroid(android)
        android.defaultConfig.targetSdk = buildVersions.compileSdk
        android.defaultConfig.ndk.abiFilters += Abi.entries.map(Abi::directory)
    }
}
