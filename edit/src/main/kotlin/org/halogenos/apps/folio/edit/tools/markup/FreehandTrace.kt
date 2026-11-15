// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.tools.markup

import org.halogenos.apps.folio.edit.markup.MarkupPoint

class FreehandTrace(val first: MarkupPoint) {
    private val kept = mutableListOf(first)
    private var stride = 1
    private var traced = 1

    var latest: MarkupPoint = first
        private set

    val points: List<MarkupPoint> get() = if (kept.last() == latest) kept.toList() else kept + latest

    operator fun plusAssign(point: MarkupPoint) {
        latest = point
        if (traced++ % stride != 0) return
        kept += point
        if (kept.size < MarkupModule.MAX_STROKE_POINTS) return
        val everySecond = kept.filterIndexed { index, _ -> index % 2 == 0 }
        kept.clear()
        kept += everySecond
        stride *= 2
    }
}
