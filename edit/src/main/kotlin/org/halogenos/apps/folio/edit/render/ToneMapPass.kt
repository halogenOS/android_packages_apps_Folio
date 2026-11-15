// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.render

import org.halogenos.apps.folio.edit.plan.PixelPass
import org.halogenos.apps.folio.edit.plan.PixelStage
import org.halogenos.apps.folio.edit.video.ColorTransfer

data class ToneMapPass(val transfer: ColorTransfer) : PixelPass {
    override val stage: PixelStage get() = PixelStage.COLOR
}
