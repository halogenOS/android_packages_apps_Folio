// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.memory

import org.halogenos.apps.folio.core.bytes.ByteSize

fun interface SpareMemory {
    fun beforeLowMemory(): ByteSize
}
