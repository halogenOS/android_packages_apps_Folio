// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.video

import org.halogenos.apps.folio.gpu.gl.GlContext
import org.halogenos.apps.folio.gpu.gl.GlPlatform
import org.halogenos.apps.folio.gpu.gl.GlResources
import org.halogenos.apps.folio.gpu.gl.GlThread
import org.halogenos.apps.folio.gpu.graph.PassRenderings
import org.halogenos.apps.folio.media.transport.ProbedTransports

class LaneGlSetup(
    private val platform: GlPlatform,
    val renderings: PassRenderings,
    val probes: ProbedTransports,
) {
    suspend fun startThread(): GlThread = platform.startThread(THREAD_NAME)

    fun resources(context: GlContext): GlResources = platform.resources(context)

    private companion object {
        const val THREAD_NAME = "plan-preview"
    }
}
