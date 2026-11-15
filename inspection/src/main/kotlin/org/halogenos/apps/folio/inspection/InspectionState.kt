// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.inspection

import org.halogenos.apps.folio.core.inspection.InspectionRequest
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.Frame
import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.FrameStep
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.media.decode.DecodeFailure
import org.halogenos.apps.folio.media.decode.IndexedVideo

sealed interface FrameIndexState {
    data object Reading : FrameIndexState

    data class Read(val video: IndexedVideo) : FrameIndexState

    data class Unreadable(val cause: DecodeFailure) : FrameIndexState
}

sealed interface Display {
    data object PlayerShown : Display

    data class Inspected(val shown: Frame?, val settling: Boolean) : Display

    data class Holding(val step: FrameStep, val shown: Frame?) : Display
}

data class InspectionState(
    val size: PixelSize?,
    val index: FrameIndexState,
    val requested: InspectionRequest,
    val display: Display,
    val frameFailure: DecodeFailure?,
) {
    val frames: FrameIndex? get() = (index as? FrameIndexState.Read)?.video?.frames

    val target: SourceTime get() = requested.target

    val shown: Frame?
        get() = when (display) {
            Display.PlayerShown -> null
            is Display.Inspected -> display.shown
            is Display.Holding -> display.shown
        }

    val holding: FrameStep? get() = (display as? Display.Holding)?.step

    val settled: Boolean get() = display is Display.Inspected && !display.settling
}
