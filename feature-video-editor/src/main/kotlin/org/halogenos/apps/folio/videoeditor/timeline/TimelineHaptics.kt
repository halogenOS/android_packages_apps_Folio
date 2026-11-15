// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import org.halogenos.apps.folio.core.video.SourceTime

internal enum class TimelineHaptic(val feedback: HapticFeedbackType) {
    SNAP(HapticFeedbackType.SegmentTick),
    TRIM_LIMIT(HapticFeedbackType.GestureThresholdActivate),
    FRAME_STEP(HapticFeedbackType.SegmentFrequentTick),
}

internal class TimelineHaptics(initialFrame: SourceTime? = null) {
    private var previousSnap: SnapResult? = null
    private var atTrimLimit = false
    private var previousFrame = initialFrame

    fun snap(result: SnapResult): TimelineHaptic? {
        val previous = previousSnap
        previousSnap = result
        return TimelineHaptic.SNAP.takeIf { result.isNewTarget(previous) }
    }

    fun trimLimit(reached: Boolean): TimelineHaptic? {
        val entered = reached && !atTrimLimit
        atTrimLimit = reached
        return TimelineHaptic.TRIM_LIMIT.takeIf { entered }
    }

    fun frameStep(frame: SourceTime, ticksVisible: Boolean): TimelineHaptic? {
        val previous = previousFrame.takeIf { ticksVisible }
        previousFrame = frame.takeIf { ticksVisible }
        return TimelineHaptic.FRAME_STEP.takeIf { previous != null && previous != frame }
    }
}

internal fun HapticFeedback.perform(haptic: TimelineHaptic?) {
    haptic?.let { performHapticFeedback(it.feedback) }
}
