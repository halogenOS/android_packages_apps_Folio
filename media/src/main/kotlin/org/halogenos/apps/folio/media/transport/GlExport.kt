// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.transport

import org.halogenos.apps.folio.core.failure.ClassifiedFailure
import org.halogenos.apps.folio.core.failure.FailureClass
import org.halogenos.apps.folio.gpu.GlCapabilities
import org.halogenos.apps.folio.gpu.GlStatus
import org.halogenos.apps.folio.gpu.WorkingFormat
import org.halogenos.apps.folio.gpu.gl.GlPlatform
import org.halogenos.apps.folio.gpu.gl.GlResources
import org.halogenos.apps.folio.gpu.gl.withGlThread
import org.halogenos.apps.folio.gpu.graph.PassRenderings
import org.halogenos.apps.folio.gpu.graph.editPassRenderings
import org.halogenos.apps.folio.media.encode.EncodeEvents
import org.halogenos.apps.folio.media.encode.VideoCodecRun

class GlExport(
    val platform: GlPlatform,
    val probes: TransportProbes,
    val renderings: PassRenderings = editPassRenderings,
    val forcedFormat: WorkingFormat? = null,
) {
    suspend fun capabilities(): GlCapabilities =
        when (val status = platform.status.status()) {
            is GlStatus.Available -> status.capabilities
            GlStatus.Unavailable -> withGlThread("export-gl-capabilities") { withGl { capabilities } }
        }

    suspend fun <T> onGl(block: suspend (GlResources) -> T): T =
        withGlThread(THREAD_NAME) { withGl { platform.resources(this).use { block(it) } } }

    private companion object {
        const val THREAD_NAME = "export-gl"
    }
}

interface GlEncodeEvents : EncodeEvents {
    fun transportReplaced()
}

enum class GlContentRefusal {
    UNREPRESENTABLE_COLOR,
    NO_EXTERNAL_SAMPLING,
}

class GlContentUnsupported(val refusal: GlContentRefusal) :
    Exception("The GPU stage cannot render this video: $refusal"),
    ClassifiedFailure {
    override val failureClass: FailureClass get() = FailureClass.UNSUPPORTED_CONTENT
}

data class GlCodecRun(val codecs: VideoCodecRun, val gl: GlRun)
