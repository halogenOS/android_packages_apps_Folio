// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.render

import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.core.video.TimePoint
import org.halogenos.apps.folio.edit.plan.PixelPass

fun <T : TimePoint<T>> List<GraphSegment<T>>.passesAt(time: T): List<PixelPass> {
    val found = binarySearchBy(time) { it.span.start }
    return this[if (found >= 0) found else -found - 2].passes
}

fun VideoGraphSpec.passesAt(source: SourceTime, result: ResultTime): List<PixelPass> =
    if (sourceSegments.isEmpty()) segments.passesAt(result) else sourceSegments.passesAt(source)
