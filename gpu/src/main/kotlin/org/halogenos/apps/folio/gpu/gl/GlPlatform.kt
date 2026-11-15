// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.gl

import android.app.ActivityManager
import android.content.Context
import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.core.bytes.mebibytes
import org.halogenos.apps.folio.core.store.BuildDocuments
import org.halogenos.apps.folio.gpu.GlBudget
import org.halogenos.apps.folio.gpu.GlStatusRepository

class GlPlatform(
    val status: GlStatusRepository,
    private val shaders: ShaderSource,
    private val limit: ByteSize,
    private val generated: GeneratedTextures = GeneratedTextures.NONE,
) {
    suspend fun startThread(name: String): GlThread = GlThread.start(name)

    fun budget(): GlBudget = GlBudget(limit)

    fun resources(context: GlContext): GlResources = GlResources(context, shaders, budget(), generated)

    companion object {
        fun of(context: Context, documents: BuildDocuments, generated: GeneratedTextures): GlPlatform {
            val shaders = ShaderSource.of(context.applicationContext.assets)
            val heapClass = checkNotNull(context.getSystemService(ActivityManager::class.java)).memoryClass.mebibytes
            return GlPlatform(
                status = GlStatusRepository(documents) { GlProbe(shaders)() },
                shaders = shaders,
                limit = GlBudget.limitForHeapClass(heapClass),
                generated = generated,
            )
        }
    }
}
