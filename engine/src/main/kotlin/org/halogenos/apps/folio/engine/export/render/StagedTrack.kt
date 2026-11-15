// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.render

import org.halogenos.apps.folio.engine.export.staged.TrackCodecs
import org.halogenos.apps.folio.media.container.MuxedTrack
import org.halogenos.apps.folio.media.encode.VideoCodecRun
import org.halogenos.apps.folio.media.transport.GlRun

internal sealed interface StagedTrack {
    val muxed: MuxedTrack

    fun codecs(track: Int): TrackCodecs?

    class Remuxed(override val muxed: MuxedTrack.Video, val check: RemuxCheck) : StagedTrack {
        override fun codecs(track: Int): TrackCodecs? = null
    }

    class Encoded(override val muxed: MuxedTrack.Video, val run: VideoCodecRun, val gl: GlRun?) : StagedTrack {
        override fun codecs(track: Int): TrackCodecs =
            TrackCodecs.Video(track, run.decoder, run.encoder, run.framesByDecodedStrides, gl)
    }

    class Audio(override val muxed: MuxedTrack.Audio, val encoder: String) : StagedTrack {
        override fun codecs(track: Int): TrackCodecs = TrackCodecs.Audio(track, encoder)
    }
}
