// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.render

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TrackJobsTest {
    private val events = mutableListOf<String>()

    @Test
    fun resultsKeepTrackOrderWhileTheKindsRunTogether() = runBlocking {
        val audioRan = CompletableDeferred<Unit>()
        val kinds = listOf(ExportTrackKind.VIDEO, ExportTrackKind.AUDIO, ExportTrackKind.VIDEO)

        val results = runTrackJobs(kinds) { index, kind ->
            events += "start $index"
            if (index == 0) audioRan.await()
            if (index == 1) audioRan.complete(Unit)
            events += "end $index"
            "$kind $index"
        }

        assertEquals(listOf("VIDEO 0", "AUDIO 1", "VIDEO 2"), results)
        assertEquals(listOf("start 0", "start 1", "end 1", "end 0", "start 2", "end 2"), events)
    }

    @Test
    fun aFailedJobCancelsTheOtherAndThrowsOnceItEnded() = runBlocking {
        val videoStarted = CompletableDeferred<Unit>()
        val kinds = listOf(ExportTrackKind.VIDEO, ExportTrackKind.AUDIO, ExportTrackKind.VIDEO)

        val failure = runCatching {
            runTrackJobs(kinds) { index, _ ->
                when (index) {
                    0 -> runUntilCancelled("video") { videoStarted.complete(Unit) }
                    1 -> {
                        videoStarted.await()
                        error("audio failed")
                    }
                    else -> events += "next video"
                }
            }
        }

        assertEquals("audio failed", failure.exceptionOrNull()?.message)
        assertEquals(listOf("video ended"), events)
    }

    @Test
    fun cancellationStopsEveryJob() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val running = launch {
            runTrackJobs(listOf(ExportTrackKind.VIDEO, ExportTrackKind.AUDIO)) { _, kind ->
                runUntilCancelled("$kind") { if (kind == ExportTrackKind.AUDIO) started.complete(Unit) }
            }
            events += "returned"
        }
        started.await()
        running.cancel()
        running.join()

        assertEquals(setOf("VIDEO ended", "AUDIO ended"), events.toSet())
    }

    @Test
    fun noTrackMeansNoResult() = runBlocking {
        assertEquals(emptyList<Unit>(), runTrackJobs<Unit>(emptyList()) { _, _ -> error("no track exists") })
    }

    @Test
    fun aFailureInsideAKindStopsItsLaterTracks() {
        assertThrows(IllegalStateException::class.java) {
            runBlocking {
                runTrackJobs(listOf(ExportTrackKind.AUDIO, ExportTrackKind.AUDIO)) { index, _ ->
                    check(index != 0) { "first audio track failed" }
                    events += "second audio track"
                }
            }
        }
        assertEquals(emptyList<String>(), events)
    }

    private suspend fun runUntilCancelled(name: String, started: () -> Unit) {
        try {
            started()
            awaitCancellation()
        } finally {
            events += "$name ended"
        }
    }
}
