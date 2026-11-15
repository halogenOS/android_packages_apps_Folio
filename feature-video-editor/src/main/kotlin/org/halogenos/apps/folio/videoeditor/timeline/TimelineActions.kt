// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.edit.video.VideoCuts
import org.halogenos.apps.folio.engine.preview.EditorTransport
import org.halogenos.apps.folio.videoeditor.session.OpenedVideo
import org.halogenos.apps.folio.videoeditor.session.TrimOutcome

internal class TimelineActions(
    val video: OpenedVideo,
    val transport: EditorTransport<SourceTime>,
    val haptics: HapticFeedback,
    val geometry: () -> TimelineGeometry?,
    val timing: TimelineTiming,
    val thresholds: TimelineDetailThresholds,
    val snapRadiusPx: Float,
    private val typeTime: () -> Unit,
) {
    val facts: SourceFacts get() = video.facts
    val cuts: VideoCuts get() = video.document.value.cuts
    private val keyframes = facts.frames.keyframes(SourceTime.START, facts.end)

    fun detail(geometry: TimelineGeometry) = TimelineDetail(geometry.axis, timing, thresholds)

    fun shownKeyframes(geometry: TimelineGeometry): List<SourceTime> = detail(geometry).snapKeyframes(keyframes)

    fun playheadSnap(geometry: TimelineGeometry, cuts: VideoCuts) =
        TimelineSnap(geometry.axis, snapTargets(cuts, shownKeyframes(geometry)), snapRadiusPx)

    fun tap(hit: TimelineHit, position: Offset, cuts: VideoCuts) {
        when (hit) {
            TimelineHit.Ruler -> scrub(position, cuts)
            is TimelineHit.Part -> video.select(hit.section)
            is TimelineHit.Handle -> geometry()?.partTapAt(position, cuts, hit)?.let(video::select)
            TimelineHit.Flag -> typeTime()
            TimelineHit.Knob, TimelineHit.Strip -> Unit
        }
    }

    fun scrub(
        position: Offset,
        cuts: VideoCuts,
        steps: TimelineHaptics = TimelineHaptics(),
        snap: TimelineSnap? = null,
    ) {
        val live = geometry() ?: return
        val result = (snap ?: playheadSnap(live, cuts)).snap(live.timeAt(position.x), live.axis)
        haptics.perform(steps.snap(result))
        haptics.perform(steps.frameStep(facts.frameBoundary(result.time), detail(live).frameTicksVisible))
        transport.scrubTo(facts, result.time)
    }

    fun trim(edge: TrimEdge, time: SourceTime): Boolean =
        edge.boundsAt(time, cuts).let { video.trim(it.start, it.end) } == TrimOutcome.Trimmed

    fun trimPreviewTime(edge: TrimEdge): SourceTime = edge.previewTime(facts.frames, cuts)

    fun previewTrim(edge: TrimEdge) {
        transport.scrubTo(facts, trimPreviewTime(edge))
    }
}
