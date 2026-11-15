// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime

internal data class TimelineTiming(val meanFrameDurationUs: Double, val meanGopDurationUs: Double?) {
    init {
        require(meanFrameDurationUs.isFinite() && meanFrameDurationUs > 0.0) { "A frame lasts a positive time" }
        require(meanGopDurationUs == null || meanGopDurationUs.isFinite() && meanGopDurationUs > 0.0) {
            "A group of pictures lasts a positive time"
        }
    }

    companion object {
        fun of(duration: MediaDuration, frames: FrameIndex): TimelineTiming {
            require(!duration.isZero) { "Timing needs a video" }
            val keyframes = frames.keyframes(SourceTime.START, SourceTime.START + duration - MediaDuration(1))
            val meanGop = keyframes.firstOrNull()?.let { first -> (duration.us - first.us).toDouble() / keyframes.size }
            return TimelineTiming(duration.us.toDouble() / frames.count, meanGop)
        }
    }
}

internal data class TimelineDetailThresholds(val frameTickPx: Float, val keyframeMarkPx: Float) {
    init {
        require(frameTickPx.isFinite() && frameTickPx >= 0f) { "A frame tick threshold is a width" }
        require(keyframeMarkPx.isFinite() && keyframeMarkPx >= 0f) { "A keyframe mark threshold is a width" }
    }
}

internal enum class TimelineMarkKind {
    FRAME,
    KEYFRAME,
}

internal data class TimelineRulerMark(val kind: TimelineMarkKind, val time: SourceTime)

internal class TimelineDetail(val axis: TimelineAxis, timing: TimelineTiming, thresholds: TimelineDetailThresholds) {
    val pxPerFrame: Double = timing.meanFrameDurationUs / axis.usPerPx
    val pxPerGop: Double? = timing.meanGopDurationUs?.let { it / axis.usPerPx }
    val frameTicksVisible: Boolean = !axis.isFit && pxPerFrame > thresholds.frameTickPx
    val keyframeMarksVisible: Boolean = !axis.isFit && pxPerGop?.let { it > thresholds.keyframeMarkPx } == true

    fun snapKeyframes(keyframes: List<SourceTime>): List<SourceTime> =
        if (keyframeMarksVisible) keyframes else emptyList()

    fun rulerMarks(frames: FrameIndex): List<TimelineRulerMark> {
        val range = axis.visibleRange
        val frameMarks = if (frameTicksVisible) {
            frames.startingIn(SourceInterval(range.start, range.end + MediaDuration(1)))
                .map { TimelineRulerMark(TimelineMarkKind.FRAME, frames[it].time) }
        } else {
            emptyList()
        }
        val keyframeMarks = if (keyframeMarksVisible) {
            frames.keyframes(range.start, range.end).map { TimelineRulerMark(TimelineMarkKind.KEYFRAME, it) }
        } else {
            emptyList()
        }
        return frameMarks + keyframeMarks
    }
}
