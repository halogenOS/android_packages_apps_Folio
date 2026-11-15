// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.dsp

internal class NativeCallException(val failure: NativeFailure) :
    IllegalStateException("The native call failed: $failure")

internal fun Int.toNativeFailure(): NativeFailure =
    checkNotNull(NativeFailure.entries.singleOrNull { it.code == this }) {
        "The native library returned the unknown failure code $this"
    }

internal fun Int.checkNativeCount(): Int = also { if (it < 0) throw NativeCallException(it.toNativeFailure()) }

internal fun Int.checkNativeSuccess() {
    checkNativeCount()
}

internal fun Long.checkNativeHandle(): Long =
    also { if (it < 0) throw NativeCallException(Math.toIntExact(it).toNativeFailure()) }
