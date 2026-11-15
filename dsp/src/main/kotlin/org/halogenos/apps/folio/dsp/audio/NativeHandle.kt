// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.dsp.audio

import java.lang.ref.Cleaner
import java.lang.ref.Reference
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import org.halogenos.apps.folio.dsp.checkNativeHandle

internal class NativeHandle(created: Long, release: (Long) -> Unit) : AutoCloseable {
    private val lock = ReentrantLock()
    private var value: Long = created.checkNativeHandle()
    private val cleanable = cleaner.register(this, Release(value, release))

    fun <R> withObject(block: (Long) -> R): R =
        try {
            lock.withLock {
                check(value != 0L) { "The native object is closed" }
                block(value)
            }
        } finally {
            Reference.reachabilityFence(this)
        }

    override fun close() =
        lock.withLock {
            value = 0
            cleanable.clean()
        }

    private class Release(private val value: Long, private val release: (Long) -> Unit) : Runnable {
        override fun run() = release(value)
    }

    private companion object {
        val cleaner: Cleaner = Cleaner.create()
    }
}
