// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.plan

import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.core.bytes.mebibytes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StoragePreflightTest {
    private val reserve = StoragePreflight.RESERVE
    private val result = 100.mebibytes

    @Test
    fun anExportNeedsRoomForTwoResultsAndTheReserve() {
        val required = result + result + reserve

        assertTrue(StoragePreflight.check(required, result).allowed)
        val short = StoragePreflight.check(required - ByteSize(1), result)
        assertFalse(short.allowed)
        assertEquals(required, short.required)
        assertEquals(ByteSize(1), short.missing)
    }
}
