// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.gl

import android.os.Handler
import android.os.HandlerThread
import java.util.concurrent.Executor
import java.util.concurrent.RejectedExecutionException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

class GlThread private constructor(
    private val thread: HandlerThread,
    private val dispatcher: CoroutineDispatcher,
    private val context: GlContext,
) {
    suspend fun <T> withGl(block: suspend GlContext.() -> T): T = withContext(dispatcher) { context.block() }

    suspend fun releaseAndJoin() = withContext(NonCancellable) {
        try {
            withContext(dispatcher) { context.release() }
        } finally {
            thread.end()
        }
    }

    companion object {
        suspend fun start(name: String): GlThread {
            val thread = HandlerThread(name).apply { start() }
            val handler = Handler(thread.looper)
            val dispatcher = Executor { task ->
                if (!handler.post(task)) throw RejectedExecutionException("The GL thread $name has ended")
            }.asCoroutineDispatcher()
            val context = try {
                withContext(NonCancellable + dispatcher) { GlContext.create() }
            } catch (failure: Throwable) {
                withContext(NonCancellable) { thread.end() }
                throw failure
            }
            return GlThread(thread, dispatcher, context)
        }

        private suspend fun HandlerThread.end() {
            quitSafely()
            runInterruptible(Dispatchers.IO) { join() }
        }
    }
}

suspend fun <T> withGlThread(name: String, block: suspend GlThread.() -> T): T {
    val thread = GlThread.start(name)
    try {
        return thread.block()
    } finally {
        thread.releaseAndJoin()
    }
}
