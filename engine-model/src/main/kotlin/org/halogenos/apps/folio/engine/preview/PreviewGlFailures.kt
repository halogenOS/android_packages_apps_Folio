// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview

private const val PROCESSES_IN_A_ROW_STOPPING_GL_FOR_BUILD = 2
private const val FAILED_PREVIEWS_STOPPING_GL_FOR_PROCESS = 2

internal sealed interface GlStopDecision {
    data object GoOn : GlStopDecision

    data class StopForProcess(val processesInARow: Int) : GlStopDecision {
        val stopsForBuild: Boolean get() = processesInARow >= PROCESSES_IN_A_ROW_STOPPING_GL_FOR_BUILD
    }
}

internal class PreviewGlFailures(private val earlierProcessesInARow: Int) {
    private var failures = 0

    val stopped: Boolean get() = failures >= FAILED_PREVIEWS_STOPPING_GL_FOR_PROCESS

    fun recordFailure(): GlStopDecision {
        failures++
        return if (failures == FAILED_PREVIEWS_STOPPING_GL_FOR_PROCESS) {
            GlStopDecision.StopForProcess(earlierProcessesInARow + 1)
        } else {
            GlStopDecision.GoOn
        }
    }
}
