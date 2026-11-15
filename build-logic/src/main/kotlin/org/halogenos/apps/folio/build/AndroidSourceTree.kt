// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.build

import java.io.File
import org.gradle.api.GradleException
import org.gradle.api.Project

private const val SOURCE_TREE_VARIABLE = "ANDROID_BUILD_TOP"
private val androidxGroup = Regex("""androidx\..*""")
private val androidxPrebuilts = listOf(
    "prebuilts/sdk/current/androidx/m2repository",
    "prebuilts/misc/common/androidx-test",
)
private val multiplatformTargetSuffixes = listOf("", "-android", "-jvm")

private class AndroidSourceTree(root: File) {
    private val repositories = androidxPrebuilts.map(root::resolve)

    fun versionOf(group: String, module: String): String? {
        val groupDirectories = repositories.map { it.resolve(group.replace('.', File.separatorChar)) }
        val artifacts = multiplatformTargetSuffixes.asSequence()
            .map { suffix -> groupDirectories.map { it.resolve(module + suffix) }.filter(File::isDirectory) }
            .firstOrNull(List<File>::isNotEmpty)
            ?: return null
        val artifact = artifacts.singleOrNull()
            ?: throw GradleException("The Android source tree has $group:$module in several repositories: $artifacts")
        return artifact.listFiles(File::isDirectory)?.singleOrNull()?.name
            ?: throw GradleException("The Android source tree does not have exactly one version of $artifact")
    }
}

internal fun Project.alignAndroidxWithSourceTree() {
    val root = providers.environmentVariable(SOURCE_TREE_VARIABLE).orNull
        ?: throw GradleException("Set $SOURCE_TREE_VARIABLE to the Android source tree the app builds against")
    val tree = AndroidSourceTree(File(root))
    configurations.configureEach {
        resolutionStrategy.eachDependency {
            if (androidxGroup.matches(requested.group)) {
                tree.versionOf(requested.group, requested.name)?.let { useVersion("(,$it]") }
            }
        }
    }
}
