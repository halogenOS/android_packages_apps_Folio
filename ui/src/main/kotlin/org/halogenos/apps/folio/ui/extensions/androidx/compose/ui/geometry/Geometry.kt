// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.ui.extensions.androidx.compose.ui.geometry

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.halogenos.apps.folio.core.viewer.Extent
import org.halogenos.apps.folio.core.viewer.Point
import org.halogenos.apps.folio.core.viewer.Rect as PlaneRect

fun Rect.toPlaneRect() = PlaneRect(left, top, right, bottom)

fun Offset.toPoint() = Point(x, y)

fun Size.toExtent() = Extent(width, height)

fun Size.fittedInside(viewport: Size): Rect {
    val scale = minOf(viewport.width / width, viewport.height / height)
    val fitted = Size(width * scale, height * scale)
    return Rect(Offset((viewport.width - fitted.width) / 2, (viewport.height - fitted.height) / 2), fitted)
}
