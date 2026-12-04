// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.gl

import android.opengl.GLES30
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.memory.SpareMemory
import org.halogenos.apps.folio.gpu.GlBudget
import org.halogenos.apps.folio.gpu.GlFailure
import org.halogenos.apps.folio.gpu.GlStatus
import org.halogenos.apps.folio.gpu.RequiredExtension
import org.halogenos.apps.folio.gpu.WorkingFormat
import org.halogenos.apps.folio.gpu.program.BlurProgram
import org.halogenos.apps.folio.gpu.program.BoxHalvingProgram
import org.halogenos.apps.folio.gpu.program.CanvasFillProgram
import org.halogenos.apps.folio.gpu.program.CopyProgram
import org.halogenos.apps.folio.gpu.program.DetailCombineProgram
import org.halogenos.apps.folio.gpu.program.GeometryProgram
import org.halogenos.apps.folio.gpu.program.HdrToSdrProgram
import org.halogenos.apps.folio.gpu.program.Lanczos3Program
import org.halogenos.apps.folio.gpu.program.LightnessBoxProgram
import org.halogenos.apps.folio.gpu.program.LightnessPrefixProgram
import org.halogenos.apps.folio.gpu.program.OesToRgbProgram
import org.halogenos.apps.folio.gpu.program.OklabLightnessProgram
import org.halogenos.apps.folio.gpu.program.OklabToneProgram
import org.halogenos.apps.folio.gpu.program.OverlayProgram
import org.halogenos.apps.folio.gpu.program.PlaceProgram
import org.halogenos.apps.folio.gpu.program.ProgramSpec
import org.halogenos.apps.folio.gpu.program.RgbToYuvPackedProgram
import org.halogenos.apps.folio.gpu.program.VertexShader
import org.halogenos.apps.folio.gpu.program.YuvToRgbProgram
import org.halogenos.apps.folio.gpu.testing.onGl
import org.halogenos.apps.folio.gpu.testing.targetContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private object ProgramWithoutShader : ProgramSpec("missing", VertexShader.QUAD)

private val everyProgram = listOf(
    YuvToRgbProgram, OesToRgbProgram, RgbToYuvPackedProgram, CopyProgram,
    HdrToSdrProgram, OklabToneProgram, OklabLightnessProgram, LightnessPrefixProgram.ACROSS,
    LightnessPrefixProgram.DOWN, LightnessBoxProgram, DetailCombineProgram,
    GeometryProgram, CanvasFillProgram, BlurProgram.DOWN, BlurProgram.UP, PlaceProgram,
    BoxHalvingProgram, Lanczos3Program, OverlayProgram,
)

class GlCoreTest {
    @Test
    fun theContextIsOpenGlEs3WithTheRequiredExtensions() = onGl {
        assertTrue("OpenGL ES ${capabilities.version}", capabilities.version.major >= 3)
        assertEquals(emptySet<RequiredExtension>(), capabilities.missingExtensions)
    }

    @Test
    fun everyProgramLinksWithTheUniformsItDeclares() = onGl {
        everyProgram.forEach { programs[it] }
    }

    @Test
    fun aProgramLinksOnceAndEveryPassDrawingItSharesTheLinkedProgram() = onGl {
        val size = PixelSize(4, 4)
        val frame = framebuffers.lease(size, WorkingFormat.RGBA8)
        GlTexture.allocate(size, TextureStorage.RGBA8, TextureFilter.NEAREST).use { source ->
            val drawnWith = List(2) {
                programs.bind(CopyProgram.copy(flipped = false)).draw(frame.target, listOf(source))
                glInteger(GLES30.GL_CURRENT_PROGRAM)
            }
            assertEquals(List(2) { programs[CopyProgram].id }, drawnWith)
        }
        framebuffers.recycle(frame)
    }

    @Test
    fun aProgramWithoutItsShaderFileIsRefused() = onGl {
        val failure = assertThrows(GlFailure.ShaderUnreadable::class.java) { programs[ProgramWithoutShader] }
        assertEquals(ProgramWithoutShader.fragmentFile, failure.shader)
    }

    @Test
    fun thePoolKeepsWithinItsBudgetAndReusesIdleFramebuffers() {
        val size = PixelSize(64, 64)
        val frame = WorkingFormat.RGBA8.bytes(size)
        val budget = GlBudget(limit = frame * 3, spare = SpareMemory { frame * 3 })
        onGl(budget) {
            val leased = List(3) { framebuffers.lease(size, WorkingFormat.RGBA8) }
            val refused = assertThrows(GlFailure.OutOfMemory.Budget::class.java) {
                framebuffers.lease(size, WorkingFormat.RGBA8)
            }
            assertEquals(budget.limit, refused.charged)
            framebuffers.recycle(leased[0])
            assertSame(leased[0], framebuffers.lease(size, WorkingFormat.RGBA8))
            framebuffers.recycle(leased[1])
            val smaller = framebuffers.lease(PixelSize(32, 32), WorkingFormat.RGBA8)
            assertNotSame(leased[1], smaller)
            assertEquals(frame * 2 + WorkingFormat.RGBA8.bytes(smaller.size), budget.charged)
        }
        assertEquals(ByteSize.ZERO, budget.charged)
    }

    @Test
    fun framesLongerThanTheLargestSideAreRefused() = onGl {
        val tooLong = PixelSize(capabilities.maxSide + 1, 16)
        val graph = assertThrows(GlFailure.TooLarge::class.java) {
            FrameGraph(this, tooLong, passes = emptyList(), WorkingFormat.RGBA8)
        }
        val pool = assertThrows(GlFailure.TooLarge::class.java) { framebuffers.lease(tooLong, WorkingFormat.RGBA8) }
        assertEquals(listOf(capabilities.maxSide, capabilities.maxSide), listOf(graph.maxSide, pool.maxSide))
    }

    @Test
    fun theProbeFindsTheGpuStageWithEveryRequiredExtension() = runBlocking {
        val status = GlProbe(ShaderSource.of(targetContext.assets))()
        assertTrue("$status", status is GlStatus.Available)
        assertEquals(emptySet<RequiredExtension>(), (status as GlStatus.Available).capabilities.missingExtensions)
    }
}
