// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal suspend fun AutoCloseable.closeOnIo() = withContext(NonCancellable + Dispatchers.IO) { close() }

internal suspend inline fun <C : AutoCloseable, R> C.closingOnIoAfterFailure(block: (C) -> R): R {
    var succeeded = false
    try {
        return block(this).also { succeeded = true }
    } finally {
        if (!succeeded) closeOnIo()
    }
}

internal suspend fun <C : AutoCloseable> openOnIo(open: () -> C): C {
    var opened: C? = null
    try {
        withContext(Dispatchers.IO + NonCancellable) { opened = open() }
        currentCoroutineContext().ensureActive()
        return checkNotNull(opened)
    } catch (failure: Throwable) {
        opened?.closeOnIo()
        throw failure
    }
}
