// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.graph

import kotlin.math.roundToInt
import org.halogenos.apps.folio.core.media.PixelSize

private const val PER_MILLE = 1_000.0

internal fun PixelSize.radiusOf(perMilleOfShortSide: Int): Int =
    (shortSide * perMilleOfShortSide / PER_MILLE).roundToInt().coerceAtLeast(1)
