// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.store.BuildDocument
import org.halogenos.apps.folio.core.store.BuildDocuments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GlStatusRepositoryTest {
    private class MemoryDocuments : BuildDocuments {
        private val documents = mutableMapOf<String, String>()

        val stored: GlStatus? get() = documents.values.singleOrNull()?.let { Json.decodeFromString(it) }

        override suspend fun <T : Any> read(document: BuildDocument<T>): T? =
            documents[document.name]?.let { Json.decodeFromString(document.serializer, it) }

        override suspend fun <T : Any> write(document: BuildDocument<T>, value: T) {
            documents[document.name] = Json.encodeToString(document.serializer, value)
        }

        override suspend fun delete(document: BuildDocument<*>) {
            documents.remove(document.name)
        }
    }

    private val store = MemoryDocuments()
    private var probes = 0

    private val available = GlStatus.Available(
        GlCapabilities(
            version = GlVersion(3, 2),
            eglExtensions = emptySet(),
            glExtensions = emptySet(),
            maxTextureSize = 4096,
            maxRenderbufferSize = 4096,
            halfFloatRenderable = false,
        ),
    )

    private fun repository(probed: GlStatus?) = GlStatusRepository(store) {
        probes++
        probed
    }

    @Test
    fun aProbeThatCannotDecideIsNotKeptAndRunsAgain() = runBlocking {
        val repository = repository(probed = null)
        assertEquals(GlStatus.Unavailable, repository.status())
        assertEquals(GlStatus.Unavailable, repository.status())
        assertEquals(2, probes)
        assertNull(store.stored)
    }

    @Test
    fun aDecidedProbeIsKeptAndRunsOnce() = runBlocking {
        val repository = repository(probed = available)
        assertEquals(available, repository.status())
        assertEquals(available, repository.status())
        assertEquals(1, probes)
        assertEquals(available, store.stored)
    }

    @Test
    fun onlyAFailureOfTheDeviceTurnsTheBuildOff() = runBlocking {
        val repository = repository(probed = available)
        assertEquals(available, repository.status())
        val tooLarge = GlFailure.TooLarge(PixelSize(8192, 8192), maxSide = 4096)
        assertEquals(GlFailureEffect.SOURCE, repository.recordFailure(tooLarge))
        assertEquals(GlFailureEffect.PROCESS, repository.recordFailure(GlFailure.ContextLost()))
        assertEquals(available, repository.status())
        val missing = GlFailure.MissingExtensions(setOf(RequiredExtension.RECORDABLE))
        assertEquals(GlFailureEffect.BUILD, repository.recordFailure(missing))
        assertEquals(GlStatus.Unavailable, repository.status())
        assertEquals(1, probes)
    }
}
