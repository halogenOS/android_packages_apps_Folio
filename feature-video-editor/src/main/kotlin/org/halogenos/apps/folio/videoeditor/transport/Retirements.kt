// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.transport

import java.util.concurrent.ConcurrentLinkedQueue

internal class Retirements<T : Any>(private val join: suspend (T) -> Unit) {
    private val pending = ConcurrentLinkedQueue<T>()

    fun add(item: T) {
        pending.add(item)
    }

    suspend fun joinAll() {
        for (item in pending.toList()) {
            join(item)
            pending.remove(item)
        }
    }
}
