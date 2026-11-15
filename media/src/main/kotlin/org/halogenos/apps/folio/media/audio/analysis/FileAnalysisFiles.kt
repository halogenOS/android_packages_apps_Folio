// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.analysis

import android.util.AtomicFile
import java.io.File
import java.io.IOException
import java.time.Instant

class FileAnalysisFiles(private val directory: File) : AnalysisFiles {
    override fun list(): List<AnalysisFile> =
        directory.listFiles { file -> file.isFile && file.name.endsWith(AnalysisEntry.ENTRY_SUFFIX) }
            .orEmpty()
            .map { AnalysisFile(it.name, it.length(), Instant.ofEpochMilli(it.lastModified())) }

    override fun read(name: String): ByteArray? =
        AtomicFile(File(directory, name)).takeIf { it.baseFile.isFile }?.readFully()

    override fun write(name: String, bytes: ByteArray) {
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("The analysis cache cannot be created")
        val file = AtomicFile(File(directory, name))
        val stream = file.startWrite()
        try {
            stream.write(bytes)
            file.finishWrite(stream)
        } catch (failure: IOException) {
            file.failWrite(stream)
            throw failure
        }
    }

    override fun touch(name: String, at: Instant) {
        if (!File(directory, name).setLastModified(at.toEpochMilli())) {
            throw IOException("The analysis cache cannot mark $name as used")
        }
    }

    override fun delete(name: String) = AtomicFile(File(directory, name)).delete()
}
