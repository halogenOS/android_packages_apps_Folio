// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.analysis

import org.halogenos.apps.folio.core.video.MediaDuration

data class RmsWindows(val meanSquares: List<Double>) {
    init {
        require(meanSquares.all { it.isFinite() && it >= 0.0 }) { "A mean square is finite and not negative" }
    }

    companion object {
        val WINDOW = MediaDuration(50_000)
    }
}
