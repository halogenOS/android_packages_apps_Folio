// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.inspection

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.video.SourceTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InspectionQueueTest {
    private fun at(us: Long) = SourceTime(us)

    @Test
    fun `an end position belongs to its request until a newer request`() = runBlocking {
        val queue = InspectionQueue(this, at(30), end = at(40)) { true }
        assertEquals(at(40), queue.requested.end)
        val end = queue.request(at(30), end = at(45))
        val exact = queue.resolve(end, at(33))
        assertEquals(at(33), queue.requested.time)
        assertEquals(at(45), queue.requested.end)
        assertEquals(exact, queue.requested)
        queue.request(at(10))
        assertNull(queue.requested.end)
    }

    @Test
    fun `requests waiting behind a running presentation are skipped except the latest`() = runBlocking {
        val shown = mutableListOf<SourceTime>()
        val release = CompletableDeferred<Unit>()
        lateinit var queue: InspectionQueue
        queue = InspectionQueue(this, at(0)) {
            shown += it.time
            release.await()
            queue.markPresented(it)
            true
        }
        queue.submit(queue.request(at(10)))
        queue.submit(queue.request(at(20)))
        val latest = queue.request(at(30))
        queue.submit(latest)
        assertTrue(queue.state.value.presenting)
        release.complete(Unit)
        queue.state.first { !it.presenting }
        assertEquals(listOf(at(10), at(30)), shown)
        assertEquals(latest, queue.presented)
    }

    @Test
    fun `the latest request stays on its way while an older request waits behind it`() = runBlocking {
        val release = CompletableDeferred<Unit>()
        lateinit var queue: InspectionQueue
        queue = InspectionQueue(this, at(0)) {
            release.await()
            queue.markPresented(it)
            true
        }
        val older = queue.request(at(10))
        val latest = queue.request(at(20))
        queue.submit(latest)
        val skipped = async(start = CoroutineStart.UNDISPATCHED) { queue.await(older) }
        assertTrue(queue.state.value.presenting)
        release.complete(Unit)
        assertFalse(skipped.await())
        assertFalse(queue.state.value.presenting)
        assertEquals(latest, queue.presented)
    }

    @Test
    fun `a superseded request is neither presented nor recorded`() = runBlocking {
        val queue = InspectionQueue(this, at(0)) { error("A superseded request must not run") }
        val earlier = queue.request(at(10))
        queue.request(at(20))
        assertFalse(queue.isCurrent(earlier))
        assertFalse(queue.await(earlier))
        queue.markPresented(earlier)
        assertNull(queue.presented)
    }

    @Test
    fun `resolving keeps the version and changes only the current request`() = runBlocking {
        val queue = InspectionQueue(this, at(0)) { true }
        val earlier = queue.request(at(10))
        val current = queue.request(at(20))
        assertEquals(current.copy(time = at(25)), queue.resolve(current, at(25)))
        assertEquals(at(25), queue.requested.time)
        queue.resolve(earlier, at(15))
        assertEquals(current.copy(time = at(25)), queue.requested)
    }
}
