// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import kotlin.math.ceil
import kotlin.math.ulp
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.engine.preview.EditorTransport

internal fun SourceFacts.frameBoundary(time: SourceTime): SourceTime = frames.editBoundary(time, end)

internal fun scrubTimeAt(
    progress: Float,
    duration: MediaDuration,
    frameBoundary: (SourceTime) -> SourceTime,
): SourceTime? {
    require(!duration.isZero) { "A scrub needs a video" }
    if (!progress.isFinite()) return null
    val fraction = progress.coerceIn(0f, 1f)
    val earliestUs = ((fraction.toDouble() - fraction.ulp / 2.0) * duration.us).coerceAtLeast(0.0)
    return frameBoundary(SourceTime(ceil(earliestUs).toLong()))
}

internal fun EditorTransport<SourceTime>.scrubTo(facts: SourceFacts, time: SourceTime) {
    val current = state.value
    val requested = facts.frameBoundary(time)
    if (current.health.operable && (current.playing || requested != current.target)) scrub(requested)
}

internal fun EditorTransport<SourceTime>.scrubAt(facts: SourceFacts, progress: Float): Boolean =
    scrubTimeAt(progress, facts.duration, facts::frameBoundary)?.also { scrubTo(facts, it) } != null
