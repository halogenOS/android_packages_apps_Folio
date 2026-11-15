// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

internal class SharedLoads<K : Any, V>(private val scope: CoroutineScope, private val produce: suspend (K) -> V) {
    private val messages = Channel<Message<K, V>>(Channel.UNLIMITED)

    init {
        scope.launch { serve() }
    }

    suspend fun load(key: K): V {
        val reply = CompletableDeferred<Deferred<V>>()
        messages.trySend(Message.Load(key, reply)).getOrThrow()
        try {
            return reply.await().await()
        } finally {
            messages.trySend(Message.Release(key)).getOrThrow()
        }
    }

    private suspend fun serve() {
        val requests = mutableMapOf<K, Request<V>>()
        for (message in messages) {
            when (message) {
                is Message.Load -> {
                    val request = requests.getOrPut(message.key) { Request(scope.async { produce(message.key) }) }
                    request.users++
                    message.reply.complete(request.result)
                }
                is Message.Release -> {
                    val request = requests.getValue(message.key)
                    if (--request.users == 0) {
                        requests.remove(message.key)
                        request.result.cancel()
                    }
                }
            }
        }
    }
}

private sealed interface Message<K, V> {
    val key: K

    class Load<K, V>(override val key: K, val reply: CompletableDeferred<Deferred<V>>) : Message<K, V>

    class Release<K, V>(override val key: K) : Message<K, V>
}

private class Request<V>(val result: Deferred<V>) {
    var users = 0
}
