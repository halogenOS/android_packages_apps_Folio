// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.library

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.halogenos.apps.folio.core.media.MediaItem
import org.halogenos.apps.folio.core.media.MediaKey
import org.halogenos.apps.folio.core.media.MediaRow

sealed interface LibraryStatus {
    val reading: Boolean

    data object Reading : LibraryStatus {
        override val reading = true
    }

    data object Current : LibraryStatus {
        override val reading = false
    }

    data class Retrying(val attempts: Int) : LibraryStatus {
        override val reading = true
    }

    data object AccessDenied : LibraryStatus {
        override val reading = false
    }
}

data class LibraryState(val media: MediaSnapshot, val status: LibraryStatus) {
    companion object {
        val INITIAL = LibraryState(MediaSnapshot.EMPTY, LibraryStatus.Reading)
    }
}

class MediaLibrary(private val source: MediaSource, access: Flow<MediaAccess>, scope: CoroutineScope) {
    private val mutableState = MutableStateFlow(LibraryState.INITIAL)
    private val requests = Channel<ReadRequest>(Channel.UNLIMITED)
    val state: StateFlow<LibraryState> = mutableState.asStateFlow()

    init {
        scope.launch { access.distinctUntilChanged().collect { requests.send(ReadRequest(MediaChange.Everything)) } }
        scope.launch { source.changes().collect { requests.send(ReadRequest(it)) } }
        scope.launch { serve() }
    }

    suspend fun reread(keys: Collection<MediaKey>) {
        val done = CompletableDeferred<Unit>()
        requests.send(ReadRequest(MediaChange.Rows(keys.mapTo(hashSetOf(), MediaKey::row)), listOf(done)))
        done.await()
    }

    private suspend fun serve() {
        var unserved: ReadRequest? = null
        var attempts = 0
        while (true) {
            val arrived = if (unserved == null) requests.receive() else withTimeoutOrNull(retryWait(attempts)) {
                requests.receive()
            }
            val request = (listOfNotNull(unserved, arrived) + generateSequence { requests.tryReceive().getOrNull() })
                .reduce(ReadRequest::plus)
            val failure = read(request.change)
            attempts = if (failure == LibraryFailure.UNAVAILABLE) attempts + 1 else 0
            unserved = request.takeIf { attempts > 0 }
            mutableState.update { it.copy(status = statusAfter(failure, attempts)) }
            if (unserved == null) request.done.forEach { it.complete(Unit) }
        }
    }

    private suspend fun read(change: MediaChange): LibraryFailure? =
        try {
            when (change) {
                MediaChange.Everything -> readEverything()
                is MediaChange.Rows -> readRows(change.rows)
            }
            null
        } catch (exception: LibraryReadException) {
            exception.failure
        }

    private suspend fun readEverything() {
        mutableState.update { it.copy(status = LibraryStatus.Reading) }
        val showFirstWindow = state.value.media.items.isEmpty()
        val items = mutableListOf<MediaItem>()
        source.readAll().collect { window ->
            if (showFirstWindow && items.isEmpty()) mutableState.update { it.copy(media = MediaSnapshot.of(window)) }
            items += window
        }
        mutableState.update { it.copy(media = MediaSnapshot.of(items)) }
    }

    private suspend fun readRows(rows: Set<MediaRow>) {
        if (rows.isEmpty()) return
        val found = source.read(rows)
        val missing = rows - found.mapTo(hashSetOf()) { it.key.row }
        mutableState.update { it.copy(media = it.media.updated(found, missing)) }
    }

    private class ReadRequest(val change: MediaChange, val done: List<CompletableDeferred<Unit>> = emptyList()) {
        operator fun plus(other: ReadRequest) = ReadRequest(change + other.change, done + other.done)
    }
}

private fun statusAfter(failure: LibraryFailure?, attempts: Int): LibraryStatus = when (failure) {
    null -> LibraryStatus.Current
    LibraryFailure.ACCESS_DENIED -> LibraryStatus.AccessDenied
    LibraryFailure.UNAVAILABLE -> LibraryStatus.Retrying(attempts)
}
