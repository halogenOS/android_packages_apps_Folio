// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.transport

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.halogenos.apps.folio.edit.video.ColorDescription
import org.halogenos.apps.folio.edit.video.ColorRange
import org.halogenos.apps.folio.edit.video.ColorStandard
import org.halogenos.apps.folio.edit.video.ColorTransfer
import org.halogenos.apps.folio.gpu.AcceptedTransports
import org.halogenos.apps.folio.media.decode.DeviceDecoder
import org.halogenos.apps.folio.media.memory.DeviceMemory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TransportProbesTest {
    private class RecordedMemory(var entries: List<ProbeResult> = emptyList()) : DeviceMemory<ProbeResult> {
        override suspend fun load(): List<ProbeResult> = entries

        override suspend fun save(entries: List<ProbeResult>) {
            this.entries = entries
        }
    }

    private val bt709 = ColorDescription(ColorStandard.BT709, ColorRange.LIMITED, ColorTransfer.SDR_VIDEO)

    private fun result(codec: String, accepted: Boolean = true, transport: FastTransport = FastTransport.OES_INPUT) =
        ProbeResult(ProbeKey(transport, codec, bt709), accepted)

    @Test
    fun resultsReadBackAsTheyWereStored() {
        val stored = ListSerializer(ProbeResult.serializer())
        val results = listOf(
            result("c2.android.avc.decoder", accepted = false),
            result("c2.android.hevc.decoder", transport = FastTransport.OES_INPUT_READBACK),
            result("c2.android.avc.encoder", transport = FastTransport.ENCODER_SURFACE),
            result("c2.android.hevc.encoder", transport = FastTransport.ENCODER_SURFACE_EXTERNAL),
        )

        assertEquals(results, Json.decodeFromString(stored, Json.encodeToString(stored, results)))
    }

    @Test
    fun planeComparisonAndExternalReadbackAreStoredApart() = runBlocking {
        val probes = TransportProbes.load(RecordedMemory())
        val compared = ProbeKey.oesInput("decoder", bt709, externalOnly = false)
        val readback = ProbeKey.oesInput("decoder", bt709, externalOnly = true)

        probes.record(ProbeResult(compared, accepted = true))
        probes.record(ProbeResult(readback, accepted = false))

        assertEquals(true, probes.accepted(compared))
        assertEquals(false, probes.accepted(readback))
        assertEquals(FastTransport.ENCODER_SURFACE, ProbeKey.encoderSurface("encoder", bt709, false).transport)
        assertEquals(FastTransport.ENCODER_SURFACE_EXTERNAL, ProbeKey.encoderSurface("encoder", bt709, true).transport)
    }

    @Test
    fun aRecordedResultReplacesTheResultOfItsKeyAndIsStored() = runBlocking {
        val memory = RecordedMemory(listOf(result("decoder"), result("encoder")))
        val probes = TransportProbes.load(memory)

        probes.record(result("decoder", accepted = false))

        assertEquals(false, probes.accepted(result("decoder").key))
        assertNull(probes.accepted(result("other").key))
        assertEquals(listOf(result("decoder", accepted = false), result("encoder")), memory.entries)
    }

    @Test
    fun thePreviewSeesOnlyAnAcceptedComparedExternalInput() = runBlocking {
        val probes = TransportProbes.load(RecordedMemory(listOf(result("decoder"), result("rejected", false))))

        val accepted = probes.acceptedFor(DeviceDecoder("decoder", instances = 1), bt709)
        assertEquals(AcceptedTransports(oesInput = true, encoderSurface = false), accepted)
        assertEquals(AcceptedTransports.NONE, probes.acceptedFor(DeviceDecoder("rejected", instances = 1), bt709))
    }
}
