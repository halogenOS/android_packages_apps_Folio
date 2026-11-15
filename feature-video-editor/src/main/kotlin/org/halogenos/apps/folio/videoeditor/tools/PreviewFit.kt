// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.ui.extensions.androidx.compose.ui.geometry.fittedInside

internal class PreviewFit(val frame: PixelSize, area: Size) {
    val bounds: Rect = Size(frame.width.toFloat(), frame.height.toFloat()).fittedInside(area)

    val scale: Float = bounds.width / frame.width

    fun frameOffsetAt(position: Offset): Offset = (position - bounds.topLeft) / scale

    fun frameDistance(distance: Offset): Offset = distance / scale

    fun shownRect(frameRect: Rect): Rect =
        Rect(bounds.topLeft + frameRect.topLeft * scale, bounds.topLeft + frameRect.bottomRight * scale)
}
