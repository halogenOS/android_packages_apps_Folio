// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.frame

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.geometry.CropRegion
import org.halogenos.apps.folio.edit.geometry.GeometryState
import org.halogenos.apps.folio.edit.tools.canvas.CanvasAspect
import org.halogenos.apps.folio.edit.tools.canvas.CanvasModule
import org.halogenos.apps.folio.edit.tools.canvas.CanvasState
import org.halogenos.apps.folio.edit.tools.frame.FrameModule
import org.halogenos.apps.folio.edit.video.Rotation
import org.halogenos.apps.folio.videoeditor.testing.contextOf
import org.halogenos.apps.folio.videoeditor.testing.twoSecondFacts
import org.halogenos.apps.folio.videoeditor.testing.wholeDocument
import org.halogenos.apps.folio.videoeditor.tools.VideoTools
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FrameToolTest {
    @Test
    fun theCropPreviewShowsTheUncroppedFrameWithoutChangingTheResult() {
        val tool = FrameTool()
        val geometry = GeometryState(
            rotation = Rotation.DEGREES_90,
            flipVertical = true,
            crop = CropRegion(right = 5_000),
        )
        val document = twoSecondFacts().wholeDocument()
            .with(FrameModule, EditScope.Whole, geometry)
            .with(CanvasModule, EditScope.Whole, CanvasState(aspect = CanvasAspect.SQUARE))
        val crop = runBlocking { tool.contributionFlow(twoSecondFacts().contextOf()).first() }
        val preview = crop.previewDocument(document)
        assertEquals(geometry, document.modules.effective(FrameModule, EditScope.Whole))
        assertEquals(geometry.withoutCrop(), preview.modules.effective(FrameModule, EditScope.Whole))
        assertNull(preview.modules[CanvasModule, EditScope.Whole])
    }

    @Test
    fun aCanvasMarksTheFrameTabAsEdited() {
        val tools = VideoTools(listOf(FrameTool()))
        val facts = twoSecondFacts()
        val placed = facts.wholeDocument().with(CanvasModule, EditScope.Whole, CanvasState(CanvasAspect.SQUARE))
        val context = facts.contextOf(placed, tools.registry)
        val tabs = tools.toolTabs(context, runBlocking { tools.contributions(context).first() })
        assertEquals(listOf(true), tabs.map { it.edited })
    }
}
