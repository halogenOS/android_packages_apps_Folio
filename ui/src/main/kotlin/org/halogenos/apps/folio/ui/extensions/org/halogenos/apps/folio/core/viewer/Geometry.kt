// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.ui.extensions.org.halogenos.apps.folio.core.viewer

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.halogenos.apps.folio.core.viewer.Extent
import org.halogenos.apps.folio.core.viewer.Point
import org.halogenos.apps.folio.core.viewer.Rect as PlaneRect

fun PlaneRect.toComposeRect() = Rect(left, top, right, bottom)

fun Point.toOffset() = Offset(x, y)

fun Extent.toSize() = Size(width, height)
