// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.encode

import android.media.MediaCodecInfo.CodecCapabilities
import android.media.MediaCodecInfo.EncoderCapabilities
import android.media.MediaCodecInfo.VideoCapabilities

internal class VideoEncoderCapabilities private constructor(
    val codec: CodecCapabilities,
    val video: VideoCapabilities,
    val encoder: EncoderCapabilities,
) {
    companion object {
        fun of(codec: CodecCapabilities): VideoEncoderCapabilities? {
            val video = codec.videoCapabilities ?: return null
            val encoder = codec.encoderCapabilities ?: return null
            return VideoEncoderCapabilities(codec, video, encoder)
        }
    }
}
