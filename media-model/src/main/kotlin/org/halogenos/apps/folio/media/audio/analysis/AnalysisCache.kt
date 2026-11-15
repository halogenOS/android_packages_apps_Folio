// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.analysis

import java.io.DataOutputStream
import java.io.OutputStream
import java.security.DigestOutputStream
import java.time.Clock
import java.time.Instant
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import org.halogenos.apps.folio.core.digest.digestToHex
import org.halogenos.apps.folio.core.digest.sha256Digest
import org.halogenos.apps.folio.edit.video.SourceIdentity

enum class AnalysisKind(val storedName: String, val schema: Int) {
    WAVEFORM(storedName = "waveform", schema = 1),
    RMS(storedName = "rms", schema = 1),
    LOUDNESS(storedName = "loudness", schema = 1),
}

data class AnalysisEntry(val source: SourceIdentity, val kind: AnalysisKind, val variant: String = "") {
    val fileName: String
        get() {
            val digest = sha256Digest()
            DataOutputStream(DigestOutputStream(OutputStream.nullOutputStream(), digest)).use { fields ->
                fields.writeUTF(source.value)
                fields.writeUTF(kind.storedName)
                fields.writeInt(kind.schema)
                fields.writeUTF(variant)
            }
            return digest.digestToHex() + ENTRY_SUFFIX
        }

    companion object {
        const val ENTRY_SUFFIX = ".bin"
    }
}

data class AnalysisFile(val name: String, val size: Long, val lastUsed: Instant)

interface AnalysisFiles {
    fun list(): List<AnalysisFile>

    fun read(name: String): ByteArray?

    fun write(name: String, bytes: ByteArray)

    fun touch(name: String, at: Instant)

    fun delete(name: String)
}

sealed interface StoredAnalysis<out T> {
    data class Found<T>(val value: T) : StoredAnalysis<T>

    data object Missing : StoredAnalysis<Nothing>

    data class Unreadable(val failure: CorruptAnalysis) : StoredAnalysis<Nothing>
}

class AnalysisCache(
    private val files: AnalysisFiles,
    private val cacheQuotaBytes: () -> Long,
    private val clock: Clock,
) {
    private val lock = ReentrantLock()

    fun read(entry: AnalysisEntry): ByteArray? = lock.withLock {
        val name = entry.fileName
        files.read(name)?.also { files.touch(name, clock.instant()) }
    }

    fun write(entry: AnalysisEntry, bytes: ByteArray) = lock.withLock {
        val name = entry.fileName
        files.write(name, bytes)
        files.touch(name, clock.instant())
        val entries = files.list().sortedWith(compareBy(AnalysisFile::lastUsed, AnalysisFile::name)).toMutableList()
        var total = entries.sumOf(AnalysisFile::size)
        val quota = cacheQuotaBytes()
        while (total > quota && entries.isNotEmpty()) {
            val evicted = entries.firstOrNull { it.name != name } ?: entries.single()
            files.delete(evicted.name)
            total -= evicted.size
            entries -= evicted
        }
    }

    fun delete(entry: AnalysisEntry) = lock.withLock { files.delete(entry.fileName) }

    fun <T> readDecoded(entry: AnalysisEntry, decode: (ByteArray) -> T): StoredAnalysis<T> {
        val bytes = read(entry) ?: return StoredAnalysis.Missing
        return try {
            StoredAnalysis.Found(decode(bytes))
        } catch (failure: CorruptAnalysis) {
            delete(entry)
            StoredAnalysis.Unreadable(failure)
        }
    }
}

class CorruptAnalysis(kind: AnalysisKind) : IllegalArgumentException("A stored $kind analysis cannot be read")
