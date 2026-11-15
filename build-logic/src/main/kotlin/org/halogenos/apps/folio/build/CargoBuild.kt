// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.build

import java.io.File
import javax.inject.Inject
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations

abstract class CargoBuild : DefaultTask() {
    @get:Inject abstract val exec: ExecOperations
    @get:Inject abstract val files: FileSystemOperations

    @get:Input abstract val abi: Property<Abi>
    @get:Input abstract val minSdk: Property<Int>
    @get:Input abstract val ndkVersion: Property<String>

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val crateFiles: ConfigurableFileCollection

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val generatedSources: DirectoryProperty

    @get:Internal abstract val crateDirectory: DirectoryProperty
    @get:Internal abstract val ndkDirectory: DirectoryProperty
    @get:Internal abstract val targetDirectory: DirectoryProperty

    @get:OutputDirectory abstract val jniLibsDirectory: DirectoryProperty

    @TaskAction
    fun build() {
        val target = abi.get().rustTarget
        exec.exec {
            workingDir(crateDirectory)
            environment(abi.get().cargoLinkerVariable, ndkHostTools().resolve("bin/$target${minSdk.get()}-clang"))
            environment("OUT_DIR", generatedSources.get().asFile)
            commandLine("cargo", "build", "--release", "--locked", "--target", target)
            args("--target-dir", targetDirectory.get().asFile)
        }
        files.sync {
            from(targetDirectory.dir("$target/release")) { include("*.so") }
            into(jniLibsDirectory.dir(abi.get().directory))
        }
    }

    private fun ndkHostTools(): File {
        val prebuilt = ndkDirectory.dir("toolchains/llvm/prebuilt").get().asFile
        return prebuilt.listFiles(File::isDirectory)?.singleOrNull()
            ?: throw GradleException("The NDK does not have exactly one host toolchain in $prebuilt")
    }
}
