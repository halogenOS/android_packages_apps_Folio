// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.extensions.android.util

import android.util.AtomicFile
import java.io.OutputStream

fun AtomicFile.replaceText(text: String) = replace { it.write(text.encodeToByteArray()) }

fun AtomicFile.replace(write: (OutputStream) -> Unit) {
    baseFile.parentFile?.mkdirs()
    val stream = startWrite()
    try {
        write(stream)
        finishWrite(stream)
    } catch (failure: Throwable) {
        failWrite(stream)
        throw failure
    }
}
