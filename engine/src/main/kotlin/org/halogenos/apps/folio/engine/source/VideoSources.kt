// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.source

import android.content.Context
import android.net.Uri
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.edit.video.SourceIdentity
import org.halogenos.apps.folio.edit.video.SourceTrack
import org.halogenos.apps.folio.edit.video.TrackFormat
import org.halogenos.apps.folio.engine.export.plan.SourceContainer
import org.halogenos.apps.folio.engine.preview.video.PreviewSource
import org.halogenos.apps.folio.media.audio.source.SourceAudioTrack
import org.halogenos.apps.folio.media.decode.DecodeFailure
import org.halogenos.apps.folio.media.decode.DeviceDecoder
import org.halogenos.apps.folio.media.decode.DeviceFrameCodecs
import org.halogenos.apps.folio.media.decode.FileTrack
import org.halogenos.apps.folio.media.decode.FrameCodecs
import org.halogenos.apps.folio.media.decode.decoderInput
import org.halogenos.apps.folio.media.decode.readFileTracks
import org.halogenos.apps.folio.media.decode.readTrackFormats
import org.halogenos.apps.folio.media.decode.trackFormat

class VideoSource(
    val uri: Uri,
    val facts: SourceFacts,
    val videoTrack: FileTrack,
    val decoder: DeviceDecoder,
    val container: SourceContainer,
    val audio: SourceAudioTrack?,
) {
    val preview: PreviewSource get() = PreviewSource(uri, facts.frames, facts.video, decoder, audio)
}

suspend fun readVideoSource(context: Context, uri: Uri, codecs: FrameCodecs = DeviceFrameCodecs): VideoSource {
    val tracks = readFileTracks(context, uri, readTrackFormats(context, uri).indices.toList())
    val formats = tracks.map { SourceTrack(it.format.trackFormat(), it.samples) }
    if (formats.none { it.format is TrackFormat.Video }) throw DecodeFailure.WithoutVideo()
    val facts = try {
        SourceFacts(SourceIdentity(uri.toString()), assetLength = readAssetLength(context, uri), tracks = formats)
    } catch (unusable: IllegalArgumentException) {
        throw DecodeFailure.SourceUnreadable(unusable)
    }
    val video = tracks[facts.videoIndex]
    val decoder = codecs.decoderFor(video.decoderInput) ?: throw DecodeFailure.Missing(video.mime)
    val container = readSourceContainer(context, uri)
    val audio = tracks.firstOrNull { it.format.trackFormat() is TrackFormat.Audio }
        ?.let { sourceAudioTrack(context, uri, it.index, it.format, it.samples, container) }
    return VideoSource(uri, facts, video, decoder, container, audio)
}
