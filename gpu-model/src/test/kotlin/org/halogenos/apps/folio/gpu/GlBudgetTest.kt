// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu

import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.core.bytes.mebibytes
import org.halogenos.apps.folio.core.media.PixelSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class GlBudgetTest {
    private val capabilities = GlCapabilities(
        version = GlVersion(3, 0),
        eglExtensions = emptySet(),
        glExtensions = emptySet(),
        maxTextureSize = 8192,
        maxRenderbufferSize = 8192,
        halfFloatRenderable = true,
    )

    @Test
    fun aChargeOverTheLimitIsRefusedAndLeavesTheChargedBytes() {
        val budget = GlBudget(ByteSize(100))
        budget.charge(ByteSize(60))
        val refused = assertThrows(GlFailure.OutOfMemory.Budget::class.java) { budget.charge(ByteSize(41)) }
        assertEquals(ByteSize(41), refused.requested)
        assertEquals(ByteSize(60), refused.charged)
        assertEquals(ByteSize(100), refused.limit)
        assertEquals(ByteSize(60), budget.charged)
        budget.charge(ByteSize(40))
        assertEquals(ByteSize(100), budget.charged)
    }

    @Test
    fun aChargeIsGivenBackOnceAndThePeakStays() {
        val budget = GlBudget(ByteSize(100))
        val first = budget.charge(ByteSize(30))
        budget.charge(ByteSize(50))
        first.close()
        first.close()
        assertEquals(ByteSize(50), budget.charged)
        assertEquals(ByteSize(80), budget.peak)
    }

    private val deep = FramePrecision.ABOVE_EIGHT_BIT

    @Test
    fun eightBitFramesStayInRgba8() {
        val hd = PixelSize(1920, 1080)
        val chosen = WorkingFormat.choose(hd, GlBudget(160.mebibytes), capabilities, FramePrecision.EIGHT_BIT)
        assertEquals(WorkingFormat.RGBA8, chosen)
    }

    @Test
    fun rgba16fIsChosenWhenItRendersAndFourFramesFit() {
        val budget = GlBudget(160.mebibytes)
        val hd = PixelSize(1920, 1080)
        val uhd = PixelSize(3840, 2160)
        assertEquals(WorkingFormat.RGBA16F, WorkingFormat.choose(hd, budget, capabilities, deep))
        assertEquals(WorkingFormat.RGBA8, WorkingFormat.choose(uhd, budget, capabilities, deep))
        val noHalfFloat = capabilities.copy(halfFloatRenderable = false)
        assertEquals(WorkingFormat.RGBA8, WorkingFormat.choose(hd, budget, noHalfFloat, deep))
        val forced = WorkingFormat.choose(hd, budget, capabilities, deep, forced = WorkingFormat.RGBA8)
        assertEquals(WorkingFormat.RGBA8, forced)
        assertThrows(IllegalArgumentException::class.java) {
            WorkingFormat.choose(hd, budget, noHalfFloat, deep, forced = WorkingFormat.RGBA16F)
        }
    }

    @Test
    fun theLargerOfSourceAndOutputDeterminesTheSharedWorkingFormat() {
        val source = PixelSize(1920, 1080)
        val budget = GlBudget(160.mebibytes)
        assertEquals(
            WorkingFormat.RGBA8,
            WorkingFormat.chooseForFrames(source, PixelSize(3840, 2160), budget, capabilities, deep),
        )
        assertEquals(
            WorkingFormat.RGBA16F,
            WorkingFormat.chooseForFrames(source, PixelSize(1280, 720), budget, capabilities, deep),
        )
    }

    @Test
    fun framesFitWithinTheLongestSideAndAnRgba8WorkingSet() {
        val side = capabilities.maxSide
        val longest = PixelSize(side, side / 2)
        val workingSet = WorkingFormat.RGBA8.workingSet(longest)
        GlBudget(workingSet).admit(longest, capabilities)
        val long = assertThrows(GlFailure.TooLarge::class.java) {
            GlBudget(workingSet * 2).admit(PixelSize(side + 1, side / 2), capabilities)
        }
        assertEquals(side, long.maxSide)
        val small = GlBudget(workingSet - ByteSize(1))
        val refused = assertThrows(GlFailure.OutOfMemory.Budget::class.java) { small.admit(longest, capabilities) }
        assertEquals(workingSet, refused.requested)
        assertEquals(ByteSize.ZERO, small.charged)
    }

    @Test
    fun theCapabilitiesNameTheMissingExtensionsAndTheLongestSide() {
        val complete = capabilities.copy(
            eglExtensions = setOf("EGL_ANDROID_recordable", "EGL_ANDROID_presentation_time"),
            glExtensions = setOf("GL_OES_EGL_image_external"),
        )
        assertEquals(emptySet<RequiredExtension>(), complete.missingExtensions)
        assertEquals(
            setOf(RequiredExtension.PRESENTATION_TIME, RequiredExtension.EXTERNAL_IMAGE),
            complete.copy(eglExtensions = setOf("EGL_ANDROID_recordable"), glExtensions = emptySet()).missingExtensions,
        )
        assertEquals(2048, capabilities.copy(maxTextureSize = 2048).maxSide)
        assertEquals(3000, capabilities.copy(maxRenderbufferSize = 3000).maxSide)
    }
}
