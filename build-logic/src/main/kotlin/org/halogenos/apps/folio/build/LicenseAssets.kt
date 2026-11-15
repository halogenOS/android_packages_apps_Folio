// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.build

import com.android.build.api.variant.AndroidComponentsExtension
import java.io.File
import org.gradle.api.DefaultTask
import org.gradle.api.Project
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.kotlin.dsl.assign
import org.gradle.kotlin.dsl.getByName
import org.gradle.kotlin.dsl.register

private const val LICENSE_ASSET_DIRECTORY = "licenses"

abstract class LicenseAsset : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val license: RegularFileProperty

    @get:Input abstract val shippedName: Property<String>

    @get:OutputDirectory abstract val assets: DirectoryProperty

    @TaskAction
    fun copy() {
        val shipped = assets.file("$LICENSE_ASSET_DIRECTORY/${shippedName.get()}").get().asFile
        license.get().asFile.copyTo(shipped, overwrite = true)
    }
}

fun Project.shipLicense(shippedName: String, license: File) {
    val asset = tasks.register<LicenseAsset>("${shippedName}LicenseAsset") {
        this.license = license
        this.shippedName = shippedName
        assets = layout.buildDirectory.dir("generated/licenseAssets/$shippedName")
    }
    extensions.getByName<AndroidComponentsExtension<*, *, *>>("androidComponents").onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(asset, LicenseAsset::assets)
    }
}
