// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.video

import java.time.Instant
import org.halogenos.apps.folio.core.media.ContentUri
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class InputRefTest {
    private val verified =
        InputRef(ContentUri("content://audio/1"), size = 100, Instant.ofEpochMilli(20), name = "Tone", digest = null)

    @Test
    fun `unknown metadata does not match`() {
        val unknownSize = verified.copy(size = null)
        val unknownModified = verified.copy(modified = null)
        assertFalse(verified.matches(unknownSize))
        assertFalse(unknownSize.matches(verified))
        assertFalse(verified.matches(unknownModified))
        assertFalse(unknownModified.matches(verified))
    }

    @Test
    fun `content digests verify inputs with unknown metadata`() {
        val first = verified.copy(size = null, modified = null, digest = "a".repeat(64))
        assertTrue(first.matches(first.copy(name = "Renamed")))
        assertFalse(first.matches(first.copy(digest = "b".repeat(64))))
        assertFalse(first.matches(first.copy(uri = ContentUri("content://audio/2"))))
    }

    @Test
    fun `a digest is a lower case sha256`() {
        assertThrows(IllegalArgumentException::class.java) { verified.copy(digest = "A".repeat(64)) }
        assertThrows(IllegalArgumentException::class.java) { verified.copy(digest = "a".repeat(63)) }
    }
}
