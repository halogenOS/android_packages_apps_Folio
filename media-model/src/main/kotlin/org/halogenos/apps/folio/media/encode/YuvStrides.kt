// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.encode

data class PlaneStrides(val row: Int, val pixel: Int) {
    init {
        require(row > 0 && pixel > 0) { "Plane strides are positive" }
    }
}

data class YuvStrides(val y: PlaneStrides, val u: PlaneStrides, val v: PlaneStrides)
