// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CodecBudgetTest {
    private val budget = CodecBudget()
    private val decoder = DeviceDecoder("decoder", instances = 1)

    @Test
    fun `a probe fails at once on a decoder its own export holds`() = runBlocking {
        val export = budget.lease(CodecPriority.EXPORT, decoder)
        val probe = attemptLease(CodecPriority.EXPORT_PROBE)
        assertTrue("The probe waits for its own export", probe.isCompleted)
        assertTrue(probe.await().exceptionOrNull() is DecodeFailure.Exhausted)
        export.release()
    }

    @Test
    fun `a probe takes a decoder from a preview`() = runBlocking {
        val preview = budget.lease(CodecPriority.PREVIEW, decoder)
        val previewing = launch(Dispatchers.Unconfined) {
            try {
                preview.untilRevoked { awaitCancellation() }
            } finally {
                preview.release()
            }
        }
        val probe = attemptLease(CodecPriority.EXPORT_PROBE)
        assertTrue("The probe waits for the preview it revoked", probe.isCompleted)
        assertTrue(previewing.isCompleted)
        val lease = probe.await().getOrThrow()
        assertEquals(CodecPriority.EXPORT_PROBE, lease.priority)
        lease.release()
    }

    private fun CoroutineScope.attemptLease(priority: CodecPriority): Deferred<Result<CodecLease>> =
        async(Dispatchers.Unconfined) { runCatching { budget.lease(priority, decoder) } }
}
