// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.video

@JvmInline
value class ProgressClock(val origin: SourceTime) {
    fun read(native: SourceTime): SourceTime = maxOf(origin, native)
}
