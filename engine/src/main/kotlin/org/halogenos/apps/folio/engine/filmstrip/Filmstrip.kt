// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.filmstrip

import android.graphics.Bitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.memory.SpareMemory
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.media.decode.DecodeFailure

private enum class AfterTileFailure {
    NEXT_GROUP,
    NEXT_FILL,
    NEVER,
}

private val DecodeFailure.afterTileFailure: AfterTileFailure
    get() = when (this) {
        is DecodeFailure.CodecFailed, is DecodeFailure.EndedBeforeFrame -> AfterTileFailure.NEXT_GROUP
        is DecodeFailure.Missing, is DecodeFailure.Protected, is DecodeFailure.WithoutVideo -> AfterTileFailure.NEVER
        is DecodeFailure.CodecUnavailable, is DecodeFailure.SourceUnreadable -> AfterTileFailure.NEXT_FILL
    }

private class TileGroup(val keyframe: SourceTime, val frames: Set<SourceTime>)

data class FilmstripFailure(val accuracy: TileAccuracy, val cause: DecodeFailure)

private class FillRequest(val view: FilmstripView<*>?, val exactAllowed: Boolean, val clears: Int)

class Filmstrip(
    private val source: FilmstripSource,
    private val memory: SpareMemory,
    scope: CoroutineScope,
    shown: Flow<Boolean>,
    exactAllowed: Flow<Boolean>,
) {
    private val cache = TileCache<Bitmap> { ByteSize(it.allocationByteCount.toLong()) }
    private val published = MutableStateFlow<Map<SourceTime, Tile<Bitmap>>>(emptyMap())
    private val failures = MutableStateFlow<FilmstripFailure?>(null)
    private val views = MutableStateFlow<FilmstripView<*>?>(null)
    private val pauses = MutableStateFlow(0)
    private val clears = MutableStateFlow(0)
    private val refills = MutableStateFlow(0)
    private val filling = Mutex()
    private val job = Job(scope.coroutineContext[Job])
    private var tileSize: PixelSize? = null
    private var syncTiles: SyncTiles? = null
    private var exactTilesRefused = false

    val tiles: StateFlow<Map<SourceTime, Tile<Bitmap>>> = published.asStateFlow()

    val failure: StateFlow<FilmstripFailure?> = failures.asStateFlow()

    init {
        val running = combine(shown, pauses) { isShown, pauseCount -> isShown && pauseCount == 0 }
            .distinctUntilChanged()
        val exact = exactAllowed.distinctUntilChanged()
        CoroutineScope(scope.coroutineContext + job).launch {
            var cleared = 0
            try {
                combine(views, running, exact, clears, refills) { shownView, isRunning, isExact, clearCount, _ ->
                    FillRequest(shownView.takeIf { isRunning }, isExact, clearCount)
                }.collectLatest { request ->
                    if (request.clears != cleared) {
                        cleared = request.clears
                        drop()
                    }
                    val view = request.view ?: return@collectLatest releaseSyncTiles()
                    filling.withLock { if (pauses.value == 0) fill(view, request.exactAllowed) }
                }
            } finally {
                releaseSyncTiles()
            }
        }
    }

    fun show(view: FilmstripView<*>) {
        views.value = view
    }

    fun hide(view: FilmstripView<*>) {
        views.compareAndSet(view, null)
    }

    fun clear() {
        clears.update { it + 1 }
    }

    suspend fun <R> paused(block: suspend () -> R): R {
        pauses.update { it + 1 }
        try {
            filling.withLock {}
            return block()
        } finally {
            refills.update { it + 1 }
            pauses.update { it - 1 }
        }
    }

    suspend fun close() = job.cancelAndJoin()

    private suspend fun fill(view: FilmstripView<*>, exactAllowed: Boolean) {
        if (view.tileSize != tileSize) {
            drop()
            tileSize = view.tileSize
        }
        cache.growBy(memory.beforeLowMemory())
        val missing = view.groups.filterValues { frames -> frames.any { cache[it] == null } }
        try {
            if (missing.isNotEmpty()) fillSyncTiles(openedSyncTiles(), view.tileSize, missing)
        } catch (unreadable: DecodeFailure.SourceUnreadable) {
            failures.value = FilmstripFailure(TileAccuracy.SYNC_FRAME, unreadable)
            return
        } finally {
            publish()
        }
        val exact = source.exactTiles?.takeIf { exactAllowed && !exactTilesRefused } ?: return
        try {
            refine(exact, view.tileSize, view.groups)
        } finally {
            publish()
        }
    }

    private suspend fun openedSyncTiles(): SyncTiles = syncTiles ?: source.openSyncTiles().also { syncTiles = it }

    private suspend fun releaseSyncTiles() {
        val released = syncTiles ?: return
        syncTiles = null
        released.release()
    }

    private suspend fun fillSyncTiles(tiles: SyncTiles, tile: PixelSize, groups: Map<SourceTime, Set<SourceTime>>) {
        groups.forEach { (keyframe, frames) ->
            val image = tiles.tileOf(keyframe, tile) ?: return@forEach
            store(frames.associateWith { image }, TileAccuracy.SYNC_FRAME)
        }
    }

    private suspend fun refine(
        exact: FilmstripSource.ExactTiles,
        tile: PixelSize,
        groups: Map<SourceTime, Set<SourceTime>>,
    ) {
        val pending = ArrayDeque(
            groups.mapNotNull { (keyframe, frames) ->
                frames.filterNot { cache[it]?.accuracy == TileAccuracy.EXACT_FRAME }
                    .takeIf { it.isNotEmpty() }
                    ?.let { TileGroup(keyframe, it.toSet()) }
            },
        )
        while (pending.isNotEmpty()) {
            try {
                exact.whileLeased(tile) { decoder ->
                    while (pending.isNotEmpty()) {
                        val group = pending.first()
                        store(decoder.decode(group.keyframe, group.frames), TileAccuracy.EXACT_FRAME)
                        pending.removeFirst()
                    }
                }
            } catch (failure: DecodeFailure) {
                failures.value = FilmstripFailure(TileAccuracy.EXACT_FRAME, failure)
                when (failure.afterTileFailure) {
                    AfterTileFailure.NEXT_GROUP -> pending.removeFirst()
                    AfterTileFailure.NEXT_FILL -> return
                    AfterTileFailure.NEVER -> {
                        exactTilesRefused = true
                        return
                    }
                }
            }
        }
    }

    private fun drop() {
        cache.clear()
        published.value = emptyMap()
    }

    private fun store(images: Map<SourceTime, Bitmap>, accuracy: TileAccuracy) =
        images.forEach { (frame, image) -> cache.put(frame, Tile(image, accuracy)) }

    private fun publish() {
        published.value = cache.snapshot()
    }
}
