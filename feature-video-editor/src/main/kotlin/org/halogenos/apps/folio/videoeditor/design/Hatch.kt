// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.design

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp

private val HatchSpacing = 7.dp
private val HatchStroke = 1.dp

internal fun DrawScope.drawHatch(line: Color) {
    val step = HatchSpacing.toPx()
    generateSequence(-size.height) { it + step }.takeWhile { it < size.width }.forEach { x ->
        drawLine(line, Offset(x, size.height), Offset(x + size.height, 0f), HatchStroke.toPx())
    }
}

internal fun Modifier.hatched(base: Color, line: Color): Modifier = drawBehind {
    drawRect(base)
    drawHatch(line)
}
