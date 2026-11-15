// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GlVersion(val major: Int, val minor: Int) {
    init {
        require(major > 0 && minor >= 0) { "OpenGL ES $major.$minor is no version" }
    }

    override fun toString(): String = "$major.$minor"
}

enum class ExtensionApi {
    EGL,
    GL,
}

enum class RequiredExtension(val api: ExtensionApi, val extensionName: String) {
    RECORDABLE(ExtensionApi.EGL, "EGL_ANDROID_recordable"),
    PRESENTATION_TIME(ExtensionApi.EGL, "EGL_ANDROID_presentation_time"),
    EXTERNAL_IMAGE(ExtensionApi.GL, "GL_OES_EGL_image_external"),
}

@Serializable
data class GlCapabilities(
    val version: GlVersion,
    val eglExtensions: Set<String>,
    val glExtensions: Set<String>,
    val maxTextureSize: Int,
    val maxRenderbufferSize: Int,
    val halfFloatRenderable: Boolean,
) {
    init {
        require(maxTextureSize > 0 && maxRenderbufferSize > 0) { "A driver renders textures of at least one pixel" }
    }

    val maxSide: Int get() = minOf(maxTextureSize, maxRenderbufferSize)

    val missingExtensions: Set<RequiredExtension>
        get() = RequiredExtension.entries.filterTo(mutableSetOf()) { it.extensionName !in extensionsOf(it.api) }

    private fun extensionsOf(api: ExtensionApi): Set<String> =
        when (api) {
            ExtensionApi.EGL -> eglExtensions
            ExtensionApi.GL -> glExtensions
        }

    override fun toString(): String =
        "OpenGL ES $version, textures up to $maxTextureSize, renderbuffers up to $maxRenderbufferSize, " +
            "RGBA16F renderable $halfFloatRenderable, missing extensions $missingExtensions"
}

@Serializable
sealed interface GlStatus {
    @Serializable
    @SerialName("available")
    data class Available(val capabilities: GlCapabilities) : GlStatus

    @Serializable
    @SerialName("unavailable")
    data object Unavailable : GlStatus
}
