// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview

import org.halogenos.apps.folio.core.video.FrameStep
import org.halogenos.apps.folio.core.video.TimePoint
import org.halogenos.apps.folio.engine.preview.audio.AudioHealth
import org.halogenos.apps.folio.gpu.GlFailure
import org.halogenos.apps.folio.media.decode.DecodeFailure

sealed interface TransportFailure {
    val cause: Exception?

    data class Gl(override val cause: GlFailure) : TransportFailure

    data class Media(override val cause: DecodeFailure) : TransportFailure

    data object Player : TransportFailure {
        override val cause: Exception? get() = null
    }
}

sealed interface TransportHealth {
    val operable: Boolean

    data object Opening : TransportHealth {
        override val operable: Boolean get() = false
    }

    data object Ready : TransportHealth {
        override val operable: Boolean get() = true
    }

    data object FrameFailed : TransportHealth {
        override val operable: Boolean get() = true
    }

    data class Failed(val reason: TransportFailure) : TransportHealth {
        override val operable: Boolean get() = false
    }
}

data class TransportCapabilities(val pixelPasses: Boolean, val audioGraph: Boolean, val rates: Boolean)

data class TransportState<T : TimePoint<T>>(
    val health: TransportHealth,
    val playing: Boolean,
    val settling: Boolean,
    val acknowledged: T?,
    val target: T,
    val holding: FrameStep?,
    val audio: AudioHealth,
)
