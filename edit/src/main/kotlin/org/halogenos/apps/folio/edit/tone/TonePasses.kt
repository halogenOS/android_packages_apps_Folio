// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.tone

import org.halogenos.apps.folio.edit.plan.PixelPass
import org.halogenos.apps.folio.edit.plan.PixelStage
import org.halogenos.apps.folio.edit.video.Fades

data class TonePass(val color: ColorState? = null, val filter: FilterState? = null, val fades: Fades? = null) :
    PixelPass {
    override val stage: PixelStage get() = PixelStage.COLOR

    override fun fusedWith(next: PixelPass): PixelPass? =
        when (next) {
            is TonePass -> TonePass(
                color = joined(color, next.color),
                filter = joined(filter, next.filter),
                fades = joined(fades, next.fades),
            )
            else -> null
        }

    private fun <T : Any> joined(earlier: T?, later: T?): T? {
        require(earlier == null || later == null) { "A tone pass takes each setting from one module" }
        return earlier ?: later
    }
}

data class DetailPass(val color: ColorState) : PixelPass {
    override val stage: PixelStage get() = PixelStage.DETAIL
}
