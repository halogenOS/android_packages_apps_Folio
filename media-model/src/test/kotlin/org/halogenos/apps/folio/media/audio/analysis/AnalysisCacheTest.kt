// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.analysis

import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import org.halogenos.apps.folio.edit.video.SourceIdentity
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalysisCacheTest {
    private val files = MemoryAnalysisFiles()
    private var now = Instant.ofEpochMilli(100)
    private val clock = object : Clock() {
        override fun getZone() = ZoneOffset.UTC

        override fun withZone(zone: ZoneId?): Clock = this

        override fun instant(): Instant = now
    }
    private val cache = AnalysisCache(files, cacheQuotaBytes = { 150 }, clock = clock)
    private val source = SourceIdentity("source")

    private fun entry(source: String, kind: AnalysisKind, variant: String = "") =
        AnalysisEntry(SourceIdentity(source), kind, variant)

    private fun later() {
        now = now.plusMillis(1)
    }

    @Test
    fun `entries are told apart by source, kind and variant`() {
        cache.write(AnalysisEntry(source, AnalysisKind.WAVEFORM), byteArrayOf(1, 2))
        cache.write(AnalysisEntry(source, AnalysisKind.LOUDNESS), byteArrayOf(3, 4))
        assertArrayEquals(byteArrayOf(1, 2), cache.read(AnalysisEntry(source, AnalysisKind.WAVEFORM)))
        assertArrayEquals(byteArrayOf(3, 4), cache.read(AnalysisEntry(source, AnalysisKind.LOUDNESS)))
        assertNull(cache.read(entry("other", AnalysisKind.WAVEFORM)))
        assertNull(cache.read(AnalysisEntry(source, AnalysisKind.LOUDNESS, variant = "edited")))
        assertNull(cache.read(AnalysisEntry(source, AnalysisKind.RMS)))
    }

    @Test
    fun `reading marks an entry as used and writing evicts down to the limit`() {
        cache.write(entry("first", AnalysisKind.WAVEFORM), ByteArray(60))
        later()
        cache.write(entry("second", AnalysisKind.WAVEFORM), ByteArray(40))
        later()
        assertEquals(60, cache.read(entry("first", AnalysisKind.WAVEFORM))?.size)
        later()
        cache.write(entry("third", AnalysisKind.WAVEFORM), ByteArray(60))

        assertNull(cache.read(entry("second", AnalysisKind.WAVEFORM)))
        assertEquals(60, cache.read(entry("first", AnalysisKind.WAVEFORM))?.size)
        assertEquals(60, cache.read(entry("third", AnalysisKind.WAVEFORM))?.size)
        assertEquals(120L, files.list().sumOf(AnalysisFile::size))
    }

    @Test
    fun `an entry larger than the whole cache is not kept`() {
        cache.write(entry("large", AnalysisKind.WAVEFORM), ByteArray(161))
        assertNull(cache.read(entry("large", AnalysisKind.WAVEFORM)))
        assertEquals(0L, files.list().sumOf(AnalysisFile::size))
    }

    @Test
    fun `a stored entry that cannot be read is dropped`() {
        val stored = AnalysisEntry(source, AnalysisKind.RMS)
        cache.write(stored, byteArrayOf(0, 0, 0, 2, 1))
        assertTrue(cache.readDecoded(stored, StoredRms::decode) is StoredAnalysis.Unreadable)
        assertNull(cache.read(stored))
    }

    private class MemoryAnalysisFiles : AnalysisFiles {
        private class Stored(val bytes: ByteArray, var lastUsed: Instant)

        private val stored = sortedMapOf<String, Stored>()

        override fun list() =
            stored.map { (name, entry) -> AnalysisFile(name, entry.bytes.size.toLong(), entry.lastUsed) }

        override fun read(name: String) = stored[name]?.bytes?.copyOf()

        override fun write(name: String, bytes: ByteArray) {
            stored[name] = Stored(bytes.copyOf(), stored[name]?.lastUsed ?: Instant.EPOCH)
        }

        override fun touch(name: String, at: Instant) {
            stored[name]?.lastUsed = at
        }

        override fun delete(name: String) {
            stored.remove(name)
        }
    }
}
