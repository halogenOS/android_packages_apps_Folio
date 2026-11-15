// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.filmstrip

import java.math.BigInteger
import kotlin.math.roundToInt
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.core.video.TimeInterval
import org.halogenos.apps.folio.core.video.TimePoint
import org.halogenos.apps.folio.edit.video.KeptFrames
import org.halogenos.apps.folio.edit.video.SourceFacts

internal data class TileGrid(val length: MediaDuration, val count: Long) {
    init {
        require(count in 1..length.us) { "A grid over ${length.us} us cannot hold $count cells" }
    }

    fun boundary(cell: Long): MediaDuration = MediaDuration(length.us.scaledBy(cell, count))

    fun cellAt(offset: MediaDuration): Long = offset.us.scaledBy(count, length.us)

    fun cellsBefore(offset: MediaDuration): Long = offset.us.scaledUpBy(count, length.us)
}

internal data class TileCell(val grid: TileGrid, val index: Long) {
    init {
        require(index in 0 until grid.count) { "Cell $index lies outside a grid of ${grid.count}" }
    }

    val middle: MediaDuration
        get() = MediaDuration(
            (grid.length.us.toBigInteger() * (index.toBigInteger() * TWO + BigInteger.ONE) /
                (grid.count.toBigInteger() * TWO)).longValueExact(),
        )

    val parent: TileCell?
        get() = if (grid.count % 2 == 0L) TileCell(grid.copy(count = grid.count / 2), index / 2) else null
}

data class TileSlot<T : TimePoint<T>>(
    val index: Int,
    val interval: TimeInterval<T>,
    val frame: SourceTime,
    val keyframe: SourceTime,
    val coarserFrames: List<SourceTime>,
)

class FilmstripView<T : TimePoint<T>> internal constructor(val slots: List<TileSlot<T>>, val tileSize: PixelSize) {
    internal val groups: Map<SourceTime, Set<SourceTime>> =
        slots.groupBy(TileSlot<T>::keyframe, TileSlot<T>::frame).mapValues { (_, frames) -> frames.toSet() }
}

class FilmstripPlanner(frames: FrameIndex, end: SourceTime, private val upright: PixelSize) {
    constructor(facts: SourceFacts) : this(facts.frames, facts.end, facts.video.displaySize)

    private val source = SourceAxis(frames, end)

    fun sourceView(strip: PixelSize, visible: SourceInterval = source.whole): FilmstripView<SourceTime> =
        source.view(strip, visible)

    fun resultView(strip: PixelSize, kept: KeptFrames): FilmstripView<ResultTime> =
        ResultAxis(kept).let { it.view(strip, it.whole) }

    private fun <T : TimePoint<T>> FilmstripAxis<T>.view(strip: PixelSize, visible: TimeInterval<T>): FilmstripView<T> {
        val tile = upright.tileAtHeight(strip.height)
        return FilmstripView(slots(tileCount(strip.width, tile.width), visible), tile)
    }
}

internal fun PixelSize.tileAtHeight(stripHeight: Int): PixelSize =
    PixelSize((stripHeight * width.toDouble() / height).roundToInt().coerceAtLeast(1), stripHeight)

internal fun tileCount(stripWidth: Int, tileWidth: Int): Int = (stripWidth + tileWidth - 1) / tileWidth

internal fun <T : TimePoint<T>> FilmstripAxis<T>.slots(
    count: Int,
    visible: TimeInterval<T> = whole,
): List<TileSlot<T>> {
    require(visible in whole) { "The visible part ${visible.start.us}..${visible.end.us} lies outside the strip" }
    val length = whole.duration
    val fitCount = minOf(count.toLong(), length.us)
    val finest = maxOf(length.us / fitCount, 1L)
    val zoom = length / visible.duration
    val subdivision = generateSequence(1L) { it * 2 }.first { it >= zoom || it > finest / 2 }
    val grid = TileGrid(length, fitCount * subdivision)
    val cells = grid.cellAt(visible.start - whole.start) until grid.cellsBefore(visible.end - whole.start)
    return cells.mapIndexed { index, cell -> slot(index, TileCell(grid, cell)) }
}

private fun <T : TimePoint<T>> FilmstripAxis<T>.slot(index: Int, cell: TileCell): TileSlot<T> {
    val frame = frameShownAt(whole.start + cell.middle)
    val start = whole.start + cell.grid.boundary(cell.index)
    return TileSlot(
        index = index,
        interval = TimeInterval(start, whole.start + cell.grid.boundary(cell.index + 1)),
        frame = frame,
        keyframe = frames.keyframeAtOrBefore(frame) ?: frames.at(SourceTime.START).time,
        coarserFrames = generateSequence(cell.parent, TileCell::parent).map { frameShownAt(whole.start + it.middle) }
            .toList(),
    )
}

private val TWO: BigInteger = 2L.toBigInteger()

private fun Long.scaledBy(multiplier: Long, divisor: Long): Long =
    (toBigInteger() * multiplier.toBigInteger() / divisor.toBigInteger()).longValueExact()

private fun Long.scaledUpBy(multiplier: Long, divisor: Long): Long =
    ((toBigInteger() * multiplier.toBigInteger() + divisor.toBigInteger() - BigInteger.ONE) / divisor.toBigInteger())
        .longValueExact()
