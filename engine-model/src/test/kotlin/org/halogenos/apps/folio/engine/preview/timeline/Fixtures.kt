// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.timeline

import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.video.CutPlan
import org.halogenos.apps.folio.edit.video.KeptFrames
import org.halogenos.apps.folio.edit.video.ResultTimeline

val tenFrames: FrameIndex = FrameIndex.of(LongArray(10) { it * 100L }, syncTimes = longArrayOf(0, 500))

fun span(start: Long, end: Long) = SourceInterval(SourceTime(start), SourceTime(end))

fun cut(vararg spans: SourceInterval) = CutPlan(spans.toList())

fun keep(vararg spans: SourceInterval, frames: FrameIndex = tenFrames) =
    KeptFrames(frames, ResultTimeline.of(cut(*spans)))
