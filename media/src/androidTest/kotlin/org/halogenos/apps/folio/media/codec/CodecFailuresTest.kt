// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.codec

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Test

class CodecFailuresTest {
    @Test
    fun aCodecThatCouldNotBeCreatedLostItsResources() {
        assertEquals(CodecFailureKind.RESOURCES_LOST, IOException("No codec instance").codecFailureKind)
    }

    @Test
    fun aRefusedConfigurationIsPermanent() {
        assertEquals(CodecFailureKind.PERMANENT, IllegalArgumentException("configure").codecFailureKind)
    }

    @Test
    fun aFailedStartIsNotProvenPermanent() {
        assertEquals(CodecFailureKind.TRANSIENT, IllegalStateException("start").codecFailureKind)
    }
}
