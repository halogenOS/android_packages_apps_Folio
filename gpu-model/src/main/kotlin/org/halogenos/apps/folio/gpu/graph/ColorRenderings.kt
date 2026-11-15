// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.graph

import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.render.ToneMapPass
import org.halogenos.apps.folio.edit.tone.Adjustment
import org.halogenos.apps.folio.edit.tone.DetailPass
import org.halogenos.apps.folio.edit.tone.TonePass
import org.halogenos.apps.folio.edit.video.Fades
import org.halogenos.apps.folio.gpu.program.DetailCombineProgram
import org.halogenos.apps.folio.gpu.program.HdrToSdrProgram
import org.halogenos.apps.folio.gpu.program.LightnessBoxProgram
import org.halogenos.apps.folio.gpu.program.LightnessPrefixProgram
import org.halogenos.apps.folio.gpu.program.OklabLightnessProgram
import org.halogenos.apps.folio.gpu.program.OklabToneProgram

private class LightnessWindow(val radiusPerMille: Int, val maxRadius: Int) {
    fun radiusIn(frame: PixelSize): Int = frame.radiusOf(radiusPerMille).coerceAtMost(maxRadius)

    companion object {
        val FINE = LightnessWindow(radiusPerMille = 2, maxRadius = 12)
        val BROAD = LightnessWindow(radiusPerMille = 15, maxRadius = 64)
    }
}

val toneRendering = rendering<TonePass> { pass ->
    val fades = pass.fades ?: Fades()
    draw(OklabToneProgram) { frame -> OklabToneProgram.toning(pass.color, pass.filter, fades.gainAt(frame)) }
}

val detailRendering = rendering<DetailPass> { pass ->
    val source = enteringFrame
    draw(OklabLightnessProgram)
    draw(LightnessPrefixProgram.ACROSS)
    val sums = draw(LightnessPrefixProgram.DOWN)
    val fineWindow = LightnessBoxProgram.window(LightnessWindow.FINE.radiusIn(entering))
    val fine = draw(LightnessBoxProgram) { fineWindow }
    val broad = if (pass.color[Adjustment.DEFINITION] == 0) {
        fine
    } else {
        val broadWindow = LightnessBoxProgram.window(LightnessWindow.BROAD.radiusIn(entering))
        draw(LightnessBoxProgram, reads = listOf(sums)) { broadWindow }
    }
    val combining = DetailCombineProgram.combining(pass.color)
    draw(DetailCombineProgram, reads = listOf(source, fine, broad)) { combining }
}

val toneMapRendering = rendering<ToneMapPass> { pass ->
    val mapping = HdrToSdrProgram.mapping(pass.transfer)
    draw(HdrToSdrProgram) { mapping }
}
