// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.filmstrip

import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.core.video.SourceTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class TileCacheTest {
    @Test
    fun anExactTileReplacesASyncFrameButNothingReplacesAnExactTile() {
        val cache = TileCache<String> { ByteSize(1) }.apply { growBy(ByteSize(10)) }
        assertTrue(cache.put(at(1), sync("sync")))
        assertFalse(cache.put(at(1), sync("other sync")))
        assertTrue(cache.put(at(1), exact("exact")))
        assertFalse(cache.put(at(1), exact("later")))
        assertFalse(cache.put(at(1), sync("late sync")))
        assertEquals("exact", cache[at(1)]?.image)
    }

    @Test
    fun theLeastRecentlyUsedTilesLeaveFirstAndOversizedTilesAreRefused() {
        val cache = sizedByLength()
        val first = exact("aa")
        cache.put(at(1), first)
        cache.put(at(2), exact("bb"))
        assertSame(first, cache[at(1)])
        cache.put(at(3), exact("cc"))
        assertNull(cache[at(2)])
        assertEquals(setOf(at(1), at(3)), cache.snapshot().keys)
        assertFalse(cache.put(at(4), exact("eeeee")))
        assertEquals(setOf(at(1), at(3)), cache.snapshot().keys)
    }

    @Test
    fun clearingReleasesEveryTile() {
        val cache = sizedByLength()
        cache.put(at(1), exact("aa"))
        cache.put(at(2), exact("bb"))
        cache.clear()
        assertTrue(cache.snapshot().isEmpty())
        assertTrue(cache.put(at(3), exact("cc")))
        assertTrue(cache.put(at(4), exact("dd")))
        assertEquals(setOf(at(3), at(4)), cache.snapshot().keys)
    }

    @Test
    fun replacingATileFreesTheSizeOfTheOneItReplaces() {
        val cache = sizedByLength()
        cache.put(at(1), sync("aa"))
        cache.put(at(2), exact("bb"))
        cache.put(at(1), exact("cc"))
        assertEquals(setOf(at(1), at(2)), cache.snapshot().keys)
    }

    private fun sizedByLength() = TileCache<String> { ByteSize(it.length.toLong()) }.apply { growBy(ByteSize(4)) }

    private fun sync(image: String) = Tile(image, TileAccuracy.SYNC_FRAME)

    private fun exact(image: String) = Tile(image, TileAccuracy.EXACT_FRAME)

    private fun at(timeUs: Long) = SourceTime(timeUs)
}
