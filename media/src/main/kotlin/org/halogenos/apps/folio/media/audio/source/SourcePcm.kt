// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.source

import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.media.audio.DecodedPcmFormat
import org.halogenos.apps.folio.media.audio.SourceWindow
import org.halogenos.apps.folio.media.audio.framesBefore

class SourcePcm(val format: DecodedPcmFormat, private val trim: CodecDelayTrim?, private val end: SourceTime?) {
    fun window(offset: Int, size: Int, presentationUs: Long): SourceWindow {
        check(size % format.bytesPerFrame == 0) { "Decoded audio ends inside a frame" }
        val decoded = size / format.bytesPerFrame
        val trimmed = trim?.consume(presentationUs, decoded)
        val timeUs = trimmed?.timeUs ?: presentationUs
        return SourceWindow(
            offset = offset + (trimmed?.first ?: 0) * format.bytesPerFrame,
            frames = format.pcm.rate.framesBefore(end, timeUs, trimmed?.frames ?: decoded),
            timeUs = timeUs,
        )
    }
}
