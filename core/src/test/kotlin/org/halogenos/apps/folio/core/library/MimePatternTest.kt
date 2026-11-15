// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.library

import org.halogenos.apps.folio.core.media.MimeType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MimePatternTest {
    private fun pattern(text: String) = requireNotNull(MimePattern.parse(text))

    @Test
    fun `a pattern accepts exact types, groups and anything without regard to case`() {
        assertTrue(pattern("image/JPEG").matches(MimeType("IMAGE/jpeg")))
        assertFalse(pattern("image/jpeg").matches(MimeType("image/png")))
        assertTrue(pattern("video/*").matches(MimeType("video/webm")))
        assertFalse(pattern("video/*").matches(MimeType("image/png")))
        assertTrue(MimePattern.ANY.matches(MimeType("image/png")))
    }

    @Test
    fun `a file of unknown type matches only patterns of its kind`() {
        val unknown = testItem(1).copy(type = null)
        assertTrue(pattern("image/*").matches(unknown))
        assertTrue(MimePattern.ANY.matches(unknown))
        assertFalse(pattern("image/jpeg").matches(unknown))
        assertFalse(pattern("video/*").matches(unknown))
    }

    @Test
    fun `a malformed type pattern is not read`() {
        listOf("image", "/jpeg", "image/", "*/jpeg", "a/b/c", "").forEach { assertNull(it, MimePattern.parse(it)) }
        assertEquals(MimePattern.ANY, MimePattern.parse(" */* "))
    }

    @Test
    fun `a shared pattern keeps an exact format and widens mixed media`() {
        fun file(id: Int, type: String?) = testItem(id, type ?: "image/jpeg").copy(type = type?.let(::MimeType))
        fun covering(vararg types: String?) =
            MimePattern.covering(types.mapIndexed { index, type -> file(index + 1, type) }).value
        assertEquals("image/avif", covering("image/avif", "image/avif"))
        assertEquals("image/*", covering("image/heic", "image/jpeg"))
        assertEquals("image/*", covering("image/jpeg", null))
        assertEquals("video/*", covering("video/mp4", "video/webm"))
        assertEquals("*/*", covering("image/jpeg", "video/mp4"))
        assertThrows(IllegalArgumentException::class.java) { MimePattern.covering(emptyList()) }
    }
}
