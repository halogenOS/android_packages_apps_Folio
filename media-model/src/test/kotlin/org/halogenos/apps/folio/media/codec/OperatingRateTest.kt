// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.codec

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

class OperatingRateTest {
    private class FakeCodecs(
        private val creationFailure: (codec: Int) -> Throwable? = { null },
        private val configurationFailure: (codec: Int, operatingRate: Boolean) -> Throwable? = { _, _ -> null },
    ) {
        val events = mutableListOf<String>()
        private var created = 0

        fun open(): Int =
            openWithOperatingRate(
                create = {
                    val codec = ++created
                    creationFailure(codec)?.let { throw it }
                    events += "create $codec"
                    codec
                },
                configure = { operatingRate ->
                    events += "configure $this " + if (operatingRate) "with operating rate" else "without"
                    configurationFailure(this, operatingRate)?.let { throw it }
                },
                release = { events += "release $this" },
                retried = { events += "retried" },
                rejectsConfiguration = { it is IllegalArgumentException },
            )
    }

    @Test
    fun anAcceptedHintNeedsNoRetry() {
        val codecs = FakeCodecs()

        assertEquals(1, codecs.open())
        assertEquals(listOf("create 1", "configure 1 with operating rate"), codecs.events)
    }

    @Test
    fun aRejectedHintReleasesTheCodecAndConfiguresANewOneWithoutIt() {
        val codecs = FakeCodecs(configurationFailure = { _, rate -> IllegalArgumentException().takeIf { rate } })

        assertEquals(2, codecs.open())
        assertEquals(
            listOf(
                "create 1",
                "configure 1 with operating rate",
                "release 1",
                "retried",
                "create 2",
                "configure 2 without",
            ),
            codecs.events,
        )
    }

    @Test
    fun aFailedRetryReleasesItsCodecAndCarriesTheRejection() {
        val rejection = IllegalArgumentException("operating rate")
        val failure = IllegalStateException("configuration")
        val codecs = FakeCodecs(configurationFailure = { _, rate -> if (rate) rejection else failure })

        val thrown = assertThrows(IllegalStateException::class.java) { codecs.open() }

        assertSame(failure, thrown)
        assertArrayEquals(arrayOf<Throwable>(rejection), thrown.suppressed)
        assertEquals(
            listOf(
                "create 1",
                "configure 1 with operating rate",
                "release 1",
                "retried",
                "create 2",
                "configure 2 without",
                "release 2",
            ),
            codecs.events,
        )
    }

    @Test
    fun aRetryWhoseCodecCannotBeCreatedCarriesTheRejection() {
        val rejection = IllegalArgumentException("operating rate")
        val failure = IllegalStateException("no codec")
        val codecs = FakeCodecs(
            creationFailure = { codec -> failure.takeIf { codec == 2 } },
            configurationFailure = { _, _ -> rejection },
        )

        val thrown = assertThrows(IllegalStateException::class.java) { codecs.open() }

        assertSame(failure, thrown)
        assertArrayEquals(arrayOf<Throwable>(rejection), thrown.suppressed)
        assertEquals(listOf("create 1", "configure 1 with operating rate", "release 1", "retried"), codecs.events)
    }

    @Test
    fun aCodecThatCannotBeCreatedIsNoOperatingRateRetry() {
        val failure = IllegalArgumentException("no codec")
        val codecs = FakeCodecs(creationFailure = { failure })

        assertSame(failure, assertThrows(IllegalArgumentException::class.java) { codecs.open() })
        assertEquals(emptyList<String>(), codecs.events)
    }

    @Test
    fun aFailureOtherThanARejectionReleasesTheCodecWithoutARetry() {
        val failure = IllegalStateException("configured twice")
        val codecs = FakeCodecs(configurationFailure = { _, _ -> failure })

        assertSame(failure, assertThrows(IllegalStateException::class.java) { codecs.open() })
        assertEquals(listOf("create 1", "configure 1 with operating rate", "release 1"), codecs.events)
    }
}
