// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.transport

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.core.store.BuildDocuments
import org.halogenos.apps.folio.edit.video.ColorDescription
import org.halogenos.apps.folio.edit.video.ColorRange
import org.halogenos.apps.folio.edit.video.ColorStandard
import org.halogenos.apps.folio.edit.video.ColorTransfer
import org.halogenos.apps.folio.gpu.AcceptedTransports
import org.halogenos.apps.folio.media.decode.DeviceDecoder
import org.halogenos.apps.folio.media.decode.compare.SampleDifference
import org.halogenos.apps.folio.media.memory.BuildDocumentMemory
import org.halogenos.apps.folio.media.memory.DeviceMemory

@Serializable
enum class FastTransport {
    @SerialName("oesInput")
    OES_INPUT,

    @SerialName("oesInputReadback")
    OES_INPUT_READBACK,

    @SerialName("encoderSurface")
    ENCODER_SURFACE,

    @SerialName("encoderSurfaceExternal")
    ENCODER_SURFACE_EXTERNAL,
}

@Serializable
data class ProbeKey(
    val transport: FastTransport,
    val codec: String,
    val standard: ColorStandard,
    val range: ColorRange,
    val transfer: ColorTransfer,
) {
    constructor(transport: FastTransport, codec: String, color: ColorDescription) :
        this(transport, codec, color.standard, color.range, color.transfer)

    val color: ColorDescription get() = ColorDescription(standard, range, transfer)

    companion object {
        fun oesInput(decoder: String, color: ColorDescription, externalOnly: Boolean) =
            ProbeKey(if (externalOnly) FastTransport.OES_INPUT_READBACK else FastTransport.OES_INPUT, decoder, color)

        fun encoderSurface(encoder: String, color: ColorDescription, externalOnly: Boolean) =
            ProbeKey(
                if (externalOnly) FastTransport.ENCODER_SURFACE_EXTERNAL else FastTransport.ENCODER_SURFACE,
                encoder,
                color,
            )
    }
}

@Serializable
data class ProbeResult(val key: ProbeKey, val accepted: Boolean)

@Serializable
enum class ProbeOutcome {
    ACCEPTED,
    REJECTED,
    UNDECIDED,
}

data class ProbeMeasurement(val key: ProbeKey, val difference: SampleDifference?, val outcome: ProbeOutcome)

class TransportProbes private constructor(
    private val memory: DeviceMemory<ProbeResult>,
    stored: Map<ProbeKey, Boolean>,
) : ProbedTransports {
    private val results = MutableStateFlow(stored)
    private val writes = Mutex()

    fun accepted(key: ProbeKey): Boolean? = results.value[key]

    suspend fun record(result: ProbeResult) = writes.withLock {
        val next = results.value + (result.key to result.accepted)
        memory.save(next.map { (key, accepted) -> ProbeResult(key, accepted) })
        results.value = next
    }

    override suspend fun acceptedFor(decoder: DeviceDecoder, color: ColorDescription): AcceptedTransports =
        AcceptedTransports(
            oesInput = accepted(ProbeKey.oesInput(decoder.name, color, externalOnly = false)) == true,
            encoderSurface = false,
        )

    companion object {
        private const val DOCUMENT = "transportProbes"

        suspend fun load(documents: BuildDocuments) =
            load(BuildDocumentMemory(documents, DOCUMENT, ProbeResult.serializer()))

        suspend fun load(memory: DeviceMemory<ProbeResult>) =
            TransportProbes(memory, memory.load().associate { it.key to it.accepted })
    }
}
