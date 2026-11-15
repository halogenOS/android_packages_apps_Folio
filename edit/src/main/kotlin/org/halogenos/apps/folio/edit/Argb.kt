// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit

import kotlinx.serialization.Serializable

@Serializable
@JvmInline
value class Argb(val value: Int) {
    companion object {
        val BLACK = Argb(0xff000000.toInt())
    }
}
