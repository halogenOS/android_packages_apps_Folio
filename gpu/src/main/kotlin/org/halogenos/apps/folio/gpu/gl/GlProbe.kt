// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.gl

import org.halogenos.apps.folio.gpu.GlFailure
import org.halogenos.apps.folio.gpu.GlFailureKind
import org.halogenos.apps.folio.gpu.GlStatus
import org.halogenos.apps.folio.gpu.program.CopyProgram
import org.halogenos.apps.folio.gpu.program.OesToRgbProgram
import org.halogenos.apps.folio.gpu.program.YuvToRgbProgram
import org.halogenos.apps.folio.logging.warn

private val programsOfEveryGraph = listOf(YuvToRgbProgram, OesToRgbProgram, CopyProgram)

class GlProbe(private val shaders: ShaderSource) {
    suspend operator fun invoke(): GlStatus? =
        try {
            withGlThread("gl-probe") { withGl { probePrograms(this) } }
        } catch (failure: GlFailure) {
            warn("The GPU stage could not create a GL context", failure)
            failure.decidedStatus
        }

    private fun probePrograms(context: GlContext): GlStatus? {
        val capabilities = context.capabilities
        return try {
            val missing = capabilities.missingExtensions
            if (missing.isNotEmpty()) throw GlFailure.MissingExtensions(missing)
            ProgramRegistry(context, shaders).use { registry -> programsOfEveryGraph.forEach { registry[it] } }
            GlStatus.Available(capabilities)
        } catch (failure: GlFailure) {
            warn("The GPU stage cannot run with $capabilities", failure)
            failure.decidedStatus
        }
    }
}

private val GlFailure.decidedStatus: GlStatus?
    get() = GlStatus.Unavailable.takeIf { kind == GlFailureKind.DEVICE }
