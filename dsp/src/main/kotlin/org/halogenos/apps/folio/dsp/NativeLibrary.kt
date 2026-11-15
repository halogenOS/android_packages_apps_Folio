// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.dsp

internal object NativeLibrary {
    init {
        System.loadLibrary("folio_native")
    }

    fun load() = Unit
}
