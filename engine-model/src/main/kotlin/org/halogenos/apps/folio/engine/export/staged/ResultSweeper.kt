// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.staged

import java.io.File
import java.time.Instant

class ResultSweeper(private val resultsDirectory: File) {
    fun deleteEntriesOlderThan(start: Instant): List<File> = resultsDirectory.listFiles().orEmpty()
        .filter { it.lastModified() < start.toEpochMilli() }
        .filterNot(File::deleteRecursively)
}
