// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class GlStatusJsonTest {
    private val available = GlStatus.Available(
        GlCapabilities(
            version = GlVersion(3, 0),
            eglExtensions = setOf("EGL_ANDROID_recordable", "EGL_ANDROID_presentation_time"),
            glExtensions = setOf("GL_OES_EGL_image_external", "GL_EXT_color_buffer_half_float"),
            maxTextureSize = 8192,
            maxRenderbufferSize = 4096,
            halfFloatRenderable = true,
        ),
    )

    @Test
    fun aStatusReadsBackAsItWasStored() {
        for (status in listOf(available, GlStatus.Unavailable)) {
            assertEquals(status, Json.decodeFromString<GlStatus>(Json.encodeToString<GlStatus>(status)))
        }
    }

    @Test
    fun invalidCapabilitiesAreRefused() {
        val status = Json.parseToJsonElement(Json.encodeToString<GlStatus>(available)).jsonObject
        val capabilities = status.getValue("capabilities").jsonObject
        val broken = JsonObject(capabilities + ("maxTextureSize" to JsonPrimitive(0)))
        val text = JsonObject(status + ("capabilities" to broken)).toString()
        assertThrows(IllegalArgumentException::class.java) { Json.decodeFromString<GlStatus>(text) }
    }
}
