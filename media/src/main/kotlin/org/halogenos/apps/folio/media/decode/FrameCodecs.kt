// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import android.media.MediaCodec
import android.media.MediaCodecList
import android.media.MediaFormat
import java.io.IOException

interface FrameCodecs {
    suspend fun decoderFor(format: MediaFormat): DeviceDecoder?

    fun create(decoder: DeviceDecoder): MediaCodec
}

object DeviceFrameCodecs : FrameCodecs {
    override suspend fun decoderFor(format: MediaFormat): DeviceDecoder? {
        val codecs = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        val name = codecs.findDecoderForFormat(format) ?: return null
        val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
        val capabilities = codecs.codecInfos.single { it.name == name }.getCapabilitiesForType(mime)
        return DeviceDecoder(name, capabilities.maxSupportedInstances)
    }

    override fun create(decoder: DeviceDecoder): MediaCodec =
        try {
            MediaCodec.createByCodecName(decoder.name)
        } catch (failure: IOException) {
            throw failure.asStartFailure()
        } catch (failure: IllegalArgumentException) {
            throw failure.asStartFailure()
        }
}
