// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.testing

import android.app.ActivityManager
import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.bytes.mebibytes
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.dsp.image.ArgbImage
import org.halogenos.apps.folio.edit.plan.PixelPass
import org.halogenos.apps.folio.gpu.FramePrecision
import org.halogenos.apps.folio.gpu.GlBudget
import org.halogenos.apps.folio.gpu.WorkingFormat
import org.halogenos.apps.folio.gpu.gl.FrameGraph
import org.halogenos.apps.folio.gpu.gl.FrameInput
import org.halogenos.apps.folio.gpu.gl.FrameTarget
import org.halogenos.apps.folio.gpu.gl.GeneratedTextures
import org.halogenos.apps.folio.gpu.gl.GlResources
import org.halogenos.apps.folio.gpu.gl.ReadbackTarget
import org.halogenos.apps.folio.gpu.gl.ShaderSource
import org.halogenos.apps.folio.gpu.gl.withGlThread
import org.halogenos.apps.folio.gpu.graph.FrameTime
import org.halogenos.apps.folio.gpu.graph.GraphPass
import org.halogenos.apps.folio.gpu.graph.PassRenderings
import org.halogenos.apps.folio.gpu.graph.editPassRenderings

val targetContext: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

fun deviceBudget(): GlBudget {
    val heapClass = checkNotNull(targetContext.getSystemService(ActivityManager::class.java)).memoryClass
    return GlBudget(GlBudget.limitForHeapClass(heapClass.mebibytes))
}

fun <T> onGl(
    budget: GlBudget = deviceBudget(),
    generated: GeneratedTextures = GeneratedTextures.NONE,
    block: suspend GlResources.() -> T,
): T = runBlocking {
    val shaders = ShaderSource.of(targetContext.assets)
    withGlThread("gl-test") { withGl { GlResources(this, shaders, budget, generated).use { it.block() } } }
}

fun GlResources.forcedFormat(format: WorkingFormat, frame: PixelSize): WorkingFormat =
    WorkingFormat.choose(frame, budget, capabilities, FramePrecision.ABOVE_EIGHT_BIT, forced = format)

fun GlResources.drawOnce(
    input: FrameInput,
    target: FrameTarget,
    passes: List<GraphPass>,
    format: WorkingFormat,
    frame: FrameTime = FrameTime.Source,
) = FrameGraph(this, input.size, passes, forcedFormat(format, input.size)).use { graph ->
    graph.render(input, target, ResultTime.START, frame)
}

fun GlResources.rendered(
    input: FrameInput,
    format: WorkingFormat,
    passes: List<PixelPass>,
    frame: FrameTime = FrameTime.Source,
    renderings: PassRenderings = editPassRenderings,
): ArgbImage {
    val graphPasses = renderings.passesFor(passes, input.size)
    return ReadbackTarget(this, graphPasses.lastOrNull()?.size ?: input.size).use { target ->
        drawOnce(input, target, graphPasses, format, frame)
        target.argbImage()
    }
}

fun ArgbImage.renderedThrough(format: WorkingFormat, vararg passes: PixelPass): ArgbImage = onGl {
    RgbInput(this, this@renderedThrough).use { rendered(it, format, passes.toList()) }
}
