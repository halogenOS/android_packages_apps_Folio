// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.gl

import org.halogenos.apps.folio.gpu.GlBudget
import org.halogenos.apps.folio.gpu.GlCapabilities

class GlResources(
    val context: GlContext,
    shaders: ShaderSource,
    val budget: GlBudget,
    val generated: GeneratedTextures = GeneratedTextures.NONE,
) : AutoCloseable {
    val capabilities: GlCapabilities get() = context.capabilities

    val programs = ProgramRegistry(context, shaders)

    val framebuffers = FramebufferPool(context, budget)

    override fun close() {
        framebuffers.close()
        programs.close()
    }
}
