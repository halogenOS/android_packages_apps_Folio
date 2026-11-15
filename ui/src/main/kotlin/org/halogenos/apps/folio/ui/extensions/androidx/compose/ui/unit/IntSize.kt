// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.ui.extensions.androidx.compose.ui.unit

import androidx.compose.ui.unit.IntSize
import org.halogenos.apps.folio.core.media.PixelSize

fun IntSize.toPixelSize(): PixelSize? = takeIf { width > 0 && height > 0 }?.let { PixelSize(width, height) }
