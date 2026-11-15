// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.filmstrip

import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.core.video.SourceTime

private const val JDK_DEFAULT_CAPACITY = 16
private const val JDK_DEFAULT_LOAD_FACTOR = 0.75f

enum class TileAccuracy(private val rank: Int) {
    SYNC_FRAME(rank = 0),
    EXACT_FRAME(rank = 1),
    ;

    infix fun improvesOn(other: TileAccuracy): Boolean = rank > other.rank
}

class Tile<I>(val image: I, val accuracy: TileAccuracy)

fun <I> Map<SourceTime, Tile<I>>.tileFor(slot: TileSlot<*>): Tile<I>? =
    (sequenceOf(slot.frame) + slot.coarserFrames).firstNotNullOfOrNull(this::get)

internal class TileCache<I>(private val sizeOf: (I) -> ByteSize) {
    private val tiles = LinkedHashMap<SourceTime, Tile<I>>(JDK_DEFAULT_CAPACITY, JDK_DEFAULT_LOAD_FACTOR, true)
    private var used = ByteSize.ZERO
    private var limit = ByteSize.ZERO

    fun growBy(spare: ByteSize) {
        limit = used + spare
    }

    operator fun get(frame: SourceTime): Tile<I>? = tiles[frame]

    fun put(frame: SourceTime, tile: Tile<I>): Boolean {
        val size = sizeOf(tile.image)
        val current = tiles[frame]
        if (size > limit || current != null && !(tile.accuracy improvesOn current.accuracy)) return false
        current?.let { used -= sizeOf(it.image) }
        tiles[frame] = tile
        used += size
        val eldest = tiles.values.iterator()
        while (used > limit) {
            used -= sizeOf(eldest.next().image)
            eldest.remove()
        }
        return true
    }

    fun snapshot(): Map<SourceTime, Tile<I>> = tiles.toMap()

    fun clear() {
        tiles.clear()
        used = ByteSize.ZERO
    }
}
