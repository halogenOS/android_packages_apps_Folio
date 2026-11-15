// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.silence

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.video.VideoCuts
import org.halogenos.apps.folio.videoeditor.design.EditorColors
import org.halogenos.apps.folio.videoeditor.design.EditorShapes

private val BarHeight = 24.dp

@Composable
internal fun SilenceProposalBar(cuts: VideoCuts, proposals: List<SourceInterval>, modifier: Modifier = Modifier) {
    val groove = EditorColors.groove
    val kept = EditorColors.lanePrimary
    val proposed = EditorColors.destructive
    Canvas(modifier.height(BarHeight).clip(EditorShapes.Micro)) {
        drawRect(groove)
        cuts.sections.filterNot { it.removed }.forEach { drawSpan(cuts, it.visible, kept) }
        proposals.forEach { drawSpan(cuts, it, proposed) }
    }
}

private fun DrawScope.drawSpan(cuts: VideoCuts, span: SourceInterval, color: Color) {
    fun x(time: SourceTime) = ((time - SourceTime.START) / cuts.duration).toFloat() * size.width
    drawRect(color, Offset(x(span.start), 0f), Size(x(span.end) - x(span.start), size.height))
}
