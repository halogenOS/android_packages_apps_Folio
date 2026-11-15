// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.filmstrip

import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.video.KeptFrames
import org.halogenos.apps.folio.edit.video.Rate
import org.halogenos.apps.folio.edit.video.ResultTimeline
import org.halogenos.apps.folio.edit.video.Rotation
import org.halogenos.apps.folio.edit.video.TimelineSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val FRAME_US = 33_333L

class TilePlanTest {
    private val frames = FrameIndex.of(LongArray(120) { it * FRAME_US }, syncTimes = longArrayOf(0, 60 * FRAME_US))
    private val strip = SourceAxis(frames, SourceTime(4_000_000))

    @Test
    fun tilesCoverTheWholeStrip() {
        assertEquals(1, tileCount(stripWidth = 100, tileWidth = 170))
        assertEquals(3, tileCount(stripWidth = 360, tileWidth = 170))
        assertEquals(2, tileCount(stripWidth = 340, tileWidth = 170))
        assertEquals(100_000, tileCount(stripWidth = 100_000, tileWidth = 1))
    }

    @Test
    fun eachSlotShowsTheFrameAtTheMiddleOfItsSpanAndDecodesFromItsSyncFrame() {
        val slots = strip.slots(count = 4)
        assertEquals(listOf(0, 1, 2, 3), slots.map(TileSlot<SourceTime>::index))
        assertEquals(frameTimes(15, 45, 75, 105), slots.map(TileSlot<SourceTime>::frame))
        assertEquals(frameTimes(0, 0, 60, 60), slots.map(TileSlot<SourceTime>::keyframe))
    }

    @Test
    fun slotTimesStayTheSameForTheSameCountAndShareFramesAcrossCounts() {
        assertEquals(strip.slots(count = 3), strip.slots(count = 3))
        val two = strip.slots(count = 2).map(TileSlot<SourceTime>::frame)
        val six = strip.slots(count = 6).map(TileSlot<SourceTime>::frame)
        assertTrue(six.containsAll(two))
    }

    @Test
    fun zoomedSlotsKeepTheirTimesAcrossPanningAndCoverOnlyTheVisibleRange() {
        val shown = interval(1_000_000, 2_000_000)
        val panned = interval(1_100_000, 2_100_000)
        val before = strip.slots(count = 4, shown)
        val after = strip.slots(count = 4, panned)
        assertEquals(4, before.size)
        assertEquals(5, after.size)
        assertEquals(frameTimes(33, 41, 48, 56), before.map(TileSlot<SourceTime>::frame))
        assertEquals(before.map(TileSlot<SourceTime>::interval), after.take(4).map(TileSlot<SourceTime>::interval))
        assertEquals(before.map(TileSlot<SourceTime>::frame), after.take(4).map(TileSlot<SourceTime>::frame))
        assertEquals(listOf(0, 1, 2, 3, 4), after.map(TileSlot<SourceTime>::index))
        assertTrue(before.all { it.interval.intersection(shown) != null })
        assertTrue(after.all { it.interval.intersection(panned) != null })
    }

    @Test
    fun zoomedSlotsShareAGridWithinAnOctave() {
        val before = strip.slots(count = 4, interval(1_000_000, 2_500_000))
        val after = strip.slots(count = 4, interval(1_100_000, 2_300_000))
        val cells = before.map(TileSlot<SourceTime>::interval).toSet()
        assertTrue(after.any { it.interval in cells })
    }

    @Test
    fun finerSlotsUseTheCachedCoarserTileThatCoversThem() {
        val coarse = strip.slots(count = 4, interval(1_000_000, 2_000_000))
        val fine = strip.slots(count = 4, interval(1_000_000, 1_600_000))
        val cached = coarse.associate { it.frame to Tile("coarse", TileAccuracy.EXACT_FRAME) }
        fine.forEach { slot -> assertNotNull(cached.tileFor(slot)) }
    }

    @Test
    fun exactGridArithmeticCannotCreateAnExtraOrDegenerateFitSlot() {
        val cases = listOf(
            228_868_215L to 23,
            242_318_676L to 31,
            272_272_184L to 26,
            293_434_745L to 15,
            10_000_000L to 19,
            60_000_000L to 13,
            64_250_000L to 15,
            48_000_000L to 31,
        )
        cases.forEach { (durationUs, count) ->
            val slots = SourceAxis(frames, SourceTime(durationUs)).slots(count)
            assertEquals(count, slots.size)
            assertEquals(count, slots.map(TileSlot<SourceTime>::interval).distinct().size)
            assertEquals(SourceTime.START, slots.first().interval.start)
            assertEquals(SourceTime(durationUs), slots.last().interval.end)
        }
    }

    @Test
    fun aSourceWithoutSyncFramesDecodesFromItsFirstFrame() {
        val unsynced = FrameIndex.of(LongArray(10) { 1_000L + it * 100_000L })
        val slots = SourceAxis(unsynced, SourceTime(1_000_000)).slots(count = 2)
        assertEquals(listOf(SourceTime(1_000), SourceTime(1_000)), slots.map(TileSlot<SourceTime>::keyframe))
    }

    @Test
    fun tilesShowTheUprightFrameAtTheHeightOfTheStrip() {
        val landscape = PixelSize(640, 360)
        assertEquals(PixelSize(171, 96), Rotation.DEGREES_0.turn(landscape).tileAtHeight(96))
        assertEquals(PixelSize(54, 96), Rotation.DEGREES_90.turn(landscape).tileAtHeight(96))
        assertEquals(PixelSize(54, 96), Rotation.DEGREES_270.turn(landscape).tileAtHeight(96))
        assertEquals(PixelSize(171, 96), Rotation.DEGREES_180.turn(landscape).tileAtHeight(96))
        assertEquals(PixelSize(288, 288), PixelSize(48, 48).tileAtHeight(288))
        assertEquals(PixelSize(1, 2), PixelSize(10, 1_000).tileAtHeight(2))
    }

    @Test
    fun resultSlotsShowTheKeptSourceFramesOnBothSidesOfACut() {
        val result = ResultAxis(KeptFrames(frames, keptFirstAndLastSecond()))
        val slots = result.slots(count = 2)
        assertEquals(frameTimes(15, 105), slots.map(TileSlot<ResultTime>::frame))
        assertEquals(frameTimes(0, 60), slots.map(TileSlot<ResultTime>::keyframe))
        assertEquals(ResultTime(2_000_000), slots.last().interval.end)
    }

    @Test
    fun aResultPositionJustAfterACutShowsTheLastKeptFrameBeforeIt() {
        val result = ResultAxis(KeptFrames(frames, keptFirstAndLastSecond()))
        assertEquals(SourceTime(30 * FRAME_US), result.frameShownAt(ResultTime(1_000_010)))
    }

    private fun keptFirstAndLastSecond() = ResultTimeline(
        listOf(
            TimelineSpan(interval(0, 1_000_000), ResultTime.START, Rate.NORMAL),
            TimelineSpan(interval(3_000_000, 4_000_000), ResultTime(1_000_000), Rate.NORMAL),
        ),
    )

    private fun interval(startUs: Long, endUs: Long) = SourceInterval(SourceTime(startUs), SourceTime(endUs))

    private fun frameTimes(vararg frameNumbers: Long) = frameNumbers.map { SourceTime(it * FRAME_US) }
}
