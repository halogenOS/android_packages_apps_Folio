// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.cut

import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.video.SplitBlocker
import org.halogenos.apps.folio.edit.video.SplitResult
import org.halogenos.apps.folio.edit.video.VideoCuts
import org.halogenos.apps.folio.engine.preview.TransportHealth
import org.halogenos.apps.folio.engine.preview.TransportState

internal sealed interface CutAvailability {
    data class Available(val split: SplitResult.Splits) : CutAvailability

    data object WhilePlaying : CutAvailability

    sealed interface Unavailable : CutAvailability

    data object Loading : Unavailable

    sealed interface PreviewFailure : Unavailable

    data object VideoFailed : PreviewFailure

    data object FrameFailed : PreviewFailure

    data class Blocked(val blocker: SplitBlocker) : Unavailable
}

internal fun VideoCuts.cutAvailability(frames: FrameIndex, transport: TransportState<SourceTime>?): CutAvailability =
    when (transport?.health) {
        null, TransportHealth.Opening -> CutAvailability.Loading
        is TransportHealth.Failed -> CutAvailability.VideoFailed
        TransportHealth.FrameFailed -> CutAvailability.FrameFailed
        TransportHealth.Ready ->
            if (transport.playing) CutAvailability.WhilePlaying else cutAvailabilityAt(frames, transport.target)
    }

internal fun VideoCuts.cutAvailabilityAt(frames: FrameIndex, position: SourceTime): CutAvailability =
    when (val split = splitAt(frames, position)) {
        is SplitResult.Splits -> CutAvailability.Available(split)
        is SplitResult.Blocked -> CutAvailability.Blocked(split.blocker)
    }
