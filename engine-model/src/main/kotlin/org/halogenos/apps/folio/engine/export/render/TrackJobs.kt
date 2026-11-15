// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.render

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.halogenos.apps.folio.engine.export.progress.ExportStage

enum class ExportTrackKind(val stage: ExportStage) {
    VIDEO(ExportStage.VIDEO),
    AUDIO(ExportStage.AUDIO),
}

suspend fun <T> runTrackJobs(
    kinds: List<ExportTrackKind>,
    track: suspend (index: Int, kind: ExportTrackKind) -> T,
): List<T> = coroutineScope {
    val results = kinds.indices.groupBy(kinds::get)
        .map { (kind, indices) -> async { indices.associateWith { track(it, kind) } } }
        .awaitAll()
        .fold(emptyMap<Int, T>(), Map<Int, T>::plus)
    kinds.indices.map(results::getValue)
}
