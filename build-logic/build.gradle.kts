// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

buildscript {
    configurations.classpath {
        resolutionStrategy.activateDependencyLocking()
    }
}

plugins {
    `kotlin-dsl`
}

dependencyLocking {
    lockAllConfigurations()
}

kotlin.compilerOptions.allWarningsAsErrors = true

dependencies {
    compileOnly(libs.android.gradle.plugin)
    compileOnly(libs.kotlin.gradle.plugin)
    compileOnly(libs.sdk.common)
    testImplementation(libs.junit)
    testImplementation(libs.sdk.common)
}

gradlePlugin {
    plugins {
        register("jvmLibrary") {
            id = "folio.jvm-library"
            implementationClass = "org.halogenos.apps.folio.build.JvmLibraryPlugin"
        }
        register("androidLibrary") {
            id = "folio.android-library"
            implementationClass = "org.halogenos.apps.folio.build.AndroidLibraryPlugin"
        }
        register("androidApplication") {
            id = "folio.android-application"
            implementationClass = "org.halogenos.apps.folio.build.AndroidApplicationPlugin"
        }
        register("repositoryRules") {
            id = "folio.repository-rules"
            implementationClass = "org.halogenos.apps.folio.build.RepositoryRulesPlugin"
        }
        register("clipAssets") {
            id = "folio.clip-assets"
            implementationClass = "org.halogenos.apps.folio.build.ClipAssetsPlugin"
        }
        register("lucideIcons") {
            id = "folio.lucide-icons"
            implementationClass = "org.halogenos.apps.folio.build.LucideIconsPlugin"
        }
        register("nativeLibrary") {
            id = "folio.native-library"
            implementationClass = "org.halogenos.apps.folio.build.NativeLibraryPlugin"
        }
    }
}
