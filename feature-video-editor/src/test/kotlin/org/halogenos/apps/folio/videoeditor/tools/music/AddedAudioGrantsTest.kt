// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.music

import org.halogenos.apps.folio.core.access.GrantRelease
import org.halogenos.apps.folio.core.access.PersistableReadGrants
import org.halogenos.apps.folio.core.media.ContentUri
import org.junit.Assert.assertEquals
import org.junit.Test

class AddedAudioGrantsTest {
    private val first = ContentUri("content://documents/audio/1")
    private val second = ContentUri("content://documents/audio/2")
    private val grants = RecordedGrants()
    private val added = AddedAudioGrants(grants)

    @Test
    fun aGrantNoLongerReferencedIsReleasedAndAReferencedOneIsKept() {
        added.take(first)
        added.take(second)

        added.releaseExcept(setOf(second))

        assertEquals(setOf(second), grants.persisted())
        assertEquals(listOf(first), grants.released)
    }

    @Test
    fun aGrantTakenByAnEarlierProcessIsReleasedOnceUnreferenced() {
        grants.take(first)

        added.releaseExcept(emptySet())

        assertEquals(emptySet<ContentUri>(), grants.persisted())
    }

    @Test
    fun aRefusedReleaseIsReportedAndTriedAgainOnTheNextRelease() {
        added.take(first)
        grants.refusingRelease = true
        assertEquals(1, added.releaseExcept(emptySet()).size)
        grants.refusingRelease = false

        added.releaseExcept(emptySet())

        assertEquals(listOf(first), grants.released)
        assertEquals(emptySet<ContentUri>(), grants.persisted())
    }

    private class RecordedGrants : PersistableReadGrants {
        private val held = mutableSetOf<ContentUri>()
        val released = mutableListOf<ContentUri>()
        var refusingRelease = false

        override fun take(uri: ContentUri): Boolean = held.add(uri)

        override fun release(uri: ContentUri): GrantRelease = when {
            uri !in held -> GrantRelease.NotHeld
            refusingRelease -> GrantRelease.Refused(SecurityException("refused"))
            else -> {
                held -= uri
                released += uri
                GrantRelease.Released
            }
        }

        override fun persisted(): Set<ContentUri> = held.toSet()
    }
}
