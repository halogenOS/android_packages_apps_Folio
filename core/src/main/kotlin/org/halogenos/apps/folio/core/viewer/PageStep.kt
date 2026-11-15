// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.viewer

enum class PageStep(val delta: Int) {
    PREVIOUS(-1),
    NEXT(1),
    ;

    companion object {
        private const val EDGE_SHARE = 0.18f

        fun atEdge(fromStart: Float): PageStep? = when {
            fromStart < EDGE_SHARE -> PREVIOUS
            fromStart > 1f - EDGE_SHARE -> NEXT
            else -> null
        }
    }
}
