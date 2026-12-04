// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.failure.FailureClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DecoderTrialTest {
    private val hardware = DeviceDecoder("hardware", instances = 1)
    private val software = DeviceDecoder("software", instances = 1)
    private val trial = decoderTrialOf(listOf(hardware, software))

    @Test
    fun aDecoderGivingNoImageLeavesTheNextDecoderToTry() = runBlocking {
        val tried = mutableListOf<DeviceDecoder>()

        val chosen = trial.firstUsable { decoder ->
            tried += decoder
            if (decoder == hardware) throw DecodeFailure.WithoutImage(decoder)
            decoder
        }

        assertEquals(listOf(hardware, software), tried)
        assertEquals(software, chosen)
    }

    @Test
    fun aDecoderRefusingToStartForNowLeavesTheNextDecoderToTry() = runBlocking {
        val chosen = trial.firstUsable { decoder ->
            if (decoder == hardware) throw DecodeFailure.Refused(IllegalStateException("busy"), permanent = false)
            decoder
        }

        assertEquals(software, chosen)
    }

    @Test
    fun aTrialWhereEveryDecoderRefusesForGoodEndsLastingly() {
        val rejections = listOf<(DeviceDecoder) -> Exception>(
            { decoder -> DecodeFailure.WithoutImage(decoder) },
            { decoder -> DecodeFailure.WithoutImage(decoder, UnsupportedOperationException("unreadable image")) },
            { DecodeFailure.Refused(IllegalArgumentException("format"), permanent = true) },
            { DecodeFailure.CodecFailed(IllegalStateException("broken"), permanent = true) },
        )

        rejections.forEach { rejection ->
            val exhausted = exhaustedBy(rejection)

            assertTrue(exhausted.lasting)
            assertEquals(FailureClass.UNSUPPORTED_CONTENT, exhausted.failureClass)
        }
    }

    @Test
    fun aTrialWhereADecoderRefusesOnlyForNowEndsUntilTheNextAttempt() {
        val exhausted = exhaustedBy { decoder ->
            if (decoder == hardware) {
                DecodeFailure.WithoutImage(decoder)
            } else {
                DecodeFailure.Refused(IllegalStateException("busy"), permanent = false)
            }
        }

        assertFalse(exhausted.lasting)
        assertTrue(exhausted.failureClass.retryable)
        assertEquals(2, exhausted.suppressed.size)
    }

    @Test
    fun failuresThatSayNothingAboutTheDecoderEndTheTrialAtOnce() {
        val failures = listOf(
            DecodeFailure.CodecFailed(IllegalStateException("transient"), permanent = false),
            DecodeFailure.EndedBeforeFrame(),
            DecodedContentChanged(ContentDifference.COLOR_STANDARD),
        )

        failures.forEach { failure ->
            var attempts = 0
            val thrown = assertThrows(failure.javaClass) {
                runBlocking {
                    trial.firstUsable<Unit> {
                        attempts++
                        throw failure
                    }
                }
            }

            assertSame(failure, thrown)
            assertEquals(1, attempts)
        }
    }

    private fun exhaustedBy(rejection: (DeviceDecoder) -> Exception): NoUsableDecoder =
        assertThrows(NoUsableDecoder::class.java) {
            runBlocking { trial.firstUsable<Unit> { decoder -> throw rejection(decoder) } }
        }
}
