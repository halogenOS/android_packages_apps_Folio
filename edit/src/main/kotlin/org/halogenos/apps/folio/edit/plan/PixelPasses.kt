// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.plan

import org.halogenos.apps.folio.core.media.PixelSize

enum class PixelStage(val rank: Int) {
    COLOR(rank = 0),
    DETAIL(rank = 1),
    GEOMETRY(rank = 2),
    CANVAS(rank = 3),
    OVERLAY(rank = 4),
    RESAMPLE(rank = 5),
}

interface PixelPass : PlanPart {
    val stage: PixelStage

    val size: PixelSize? get() = null

    fun fusedWith(next: PixelPass): PixelPass? = null
}
