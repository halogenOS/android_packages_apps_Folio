// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.codec

import android.media.MediaFormat
import org.halogenos.apps.folio.edit.video.VideoCodec

val VideoCodec.mime: String
    get() = when (this) {
        VideoCodec.AVC -> MediaFormat.MIMETYPE_VIDEO_AVC
        VideoCodec.HEVC -> MediaFormat.MIMETYPE_VIDEO_HEVC
        VideoCodec.AV1 -> MediaFormat.MIMETYPE_VIDEO_AV1
        VideoCodec.VP9 -> MediaFormat.MIMETYPE_VIDEO_VP9
        VideoCodec.MPEG4 -> MediaFormat.MIMETYPE_VIDEO_MPEG4
        VideoCodec.H263 -> MediaFormat.MIMETYPE_VIDEO_H263
    }

fun videoCodecOf(mime: String?): VideoCodec? = VideoCodec.entries.firstOrNull { it.mime == mime }
