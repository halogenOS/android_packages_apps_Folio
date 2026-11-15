// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewGlFailuresTest {
    @Test
    fun `the second failure stops GL for the process and counts the process once`() {
        val failures = PreviewGlFailures(earlierProcessesInARow = 0)
        assertEquals(GlStopDecision.GoOn, failures.recordFailure())
        assertFalse(failures.stopped)
        val stop = failures.recordFailure()
        assertEquals(GlStopDecision.StopForProcess(processesInARow = 1), stop)
        assertFalse((stop as GlStopDecision.StopForProcess).stopsForBuild)
        assertTrue(failures.stopped)
        assertEquals(GlStopDecision.GoOn, failures.recordFailure())
    }

    @Test
    fun `a process that stops after one that stopped stops GL for the build`() {
        val failures = PreviewGlFailures(earlierProcessesInARow = 1)
        failures.recordFailure()
        val stop = failures.recordFailure() as GlStopDecision.StopForProcess
        assertTrue(stop.stopsForBuild)
    }
}
