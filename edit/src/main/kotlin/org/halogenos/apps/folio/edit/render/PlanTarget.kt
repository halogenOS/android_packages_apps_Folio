// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.render

import org.halogenos.apps.folio.edit.output.FrameAlignment
import org.halogenos.apps.folio.edit.output.ResolvedOutput
import org.halogenos.apps.folio.edit.output.ShortSide
import org.halogenos.apps.folio.edit.output.UpscaleFilter

sealed interface PlanTarget {
    val shortSide: ShortSide?
    val upscale: UpscaleFilter
    val alignment: FrameAlignment

    data object Preview : PlanTarget {
        override val shortSide: ShortSide? get() = null
        override val upscale: UpscaleFilter get() = UpscaleFilter.STANDARD
        override val alignment: FrameAlignment get() = FrameAlignment.EVEN
    }

    data class Export(val output: ResolvedOutput) : PlanTarget {
        override val shortSide: ShortSide? get() = output.settings.shortSide
        override val upscale: UpscaleFilter get() = output.settings.upscale
        override val alignment: FrameAlignment get() = output.encoder.alignment
    }
}
