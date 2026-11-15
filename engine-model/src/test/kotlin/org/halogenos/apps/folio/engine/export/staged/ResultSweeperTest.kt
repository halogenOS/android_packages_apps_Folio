// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.staged

import java.io.File
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ResultSweeperTest {
    @get:Rule val temporary = TemporaryFolder()

    private val start = Instant.ofEpochMilli(100_000_000)
    private val results by lazy { temporary.newFolder("video-results") }

    @Test
    fun `entries left by an earlier process go and entries of this process stay`() {
        val leftover = result("0b6f3f9e-8a1e-4f0e-9a43-0d6a51c7d3a1", start.toEpochMilli() - 1)
        val partial = File(results, "orphan.tmp").apply {
            writeText("partial")
            check(setLastModified(start.toEpochMilli() - 1))
        }
        val current = result("current", start.toEpochMilli())

        assertEquals(emptyList<File>(), ResultSweeper(results).deleteEntriesOlderThan(start))

        assertFalse(leftover.exists())
        assertFalse(partial.exists())
        assertTrue(current.exists())
    }

    @Test
    fun `a missing results directory needs no sweep`() {
        val missing = File(temporary.root, "missing")

        assertEquals(emptyList<File>(), ResultSweeper(missing).deleteEntriesOlderThan(start))
        assertFalse(missing.exists())
    }

    private fun result(name: String, modified: Long): File = File(results, name).apply {
        check(mkdirs())
        File(this, "result.mp4").writeText("video")
        check(setLastModified(modified))
    }
}
