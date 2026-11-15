// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.source

import android.content.Context
import android.content.res.AssetFileDescriptor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.TrackSamples
import org.halogenos.apps.folio.edit.video.TrackFormat
import org.halogenos.apps.folio.engine.export.plan.SourceContainer
import org.halogenos.apps.folio.media.audio.source.AcceptedAudioInput
import org.halogenos.apps.folio.media.audio.source.AudioContainerFacts
import org.halogenos.apps.folio.media.audio.source.SourceAudioTrack
import org.halogenos.apps.folio.media.audio.source.containerFacts
import org.halogenos.apps.folio.media.container.MatroskaOpusReader
import org.halogenos.apps.folio.media.decode.DecodeFailure
import org.halogenos.apps.folio.media.decode.readFileTracks
import org.halogenos.apps.folio.media.decode.readTrackFormats
import org.halogenos.apps.folio.media.decode.trackFormat
import org.halogenos.apps.folio.store.library.toUri

private const val READ = "r"
private const val MP4_TYPE = "video/mp4"
private val MATROSKA_TYPES = setOf("video/webm", "video/x-matroska", "audio/webm", "audio/x-matroska")

suspend fun readSourceContainer(context: Context, source: Uri): SourceContainer = withContext(Dispatchers.IO) {
    MediaMetadataRetriever().use { retriever ->
        try {
            retriever.setDataSource(context, source)
        } catch (unreadable: IllegalArgumentException) {
            throw DecodeFailure.SourceUnreadable(unreadable)
        } catch (unreadable: SecurityException) {
            throw DecodeFailure.SourceUnreadable(unreadable)
        }
        when (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)) {
            MP4_TYPE -> SourceContainer.MP4
            in MATROSKA_TYPES -> SourceContainer.MATROSKA
            else -> SourceContainer.OTHER
        }
    }
}

suspend fun readAssetLength(context: Context, source: Uri): Long? = withContext(Dispatchers.IO) {
    val asset = try {
        context.contentResolver.openAssetFileDescriptor(source, READ)
    } catch (unreadable: IOException) {
        throw DecodeFailure.SourceUnreadable(unreadable)
    } catch (unreadable: SecurityException) {
        throw DecodeFailure.SourceUnreadable(unreadable)
    }
    checkNotNull(asset) { "The provider gave no file for the source" }.use { opened ->
        opened.length.takeIf { it != AssetFileDescriptor.UNKNOWN_LENGTH }
    }
}

suspend fun audioContainerFacts(
    context: Context,
    source: Uri,
    track: Int,
    format: MediaFormat,
    container: SourceContainer,
): AudioContainerFacts =
    if (container.rebuildsOpusClock && format.getString(MediaFormat.KEY_MIME) == MediaFormat.MIMETYPE_AUDIO_OPUS) {
        MatroskaOpusReader.read(context, source, track).containerFacts()
    } else {
        val duration = format.takeIf { it.containsKey(MediaFormat.KEY_DURATION) }
            ?.getLong(MediaFormat.KEY_DURATION)?.takeIf { it >= 0 }?.let(::MediaDuration)
        AudioContainerFacts(
            presentationEnd = container.presentationEnd(duration),
            trimmedDelay = null,
        )
    }

suspend fun sourceAudioTrack(
    context: Context,
    source: Uri,
    track: Int,
    format: MediaFormat,
    samples: TrackSamples,
    container: SourceContainer,
): SourceAudioTrack {
    val facts = audioContainerFacts(context, source, track, format, container)
    return SourceAudioTrack(
        track,
        format,
        maxSampleSize = samples.maxSampleSize.takeIf { it > 0 },
        presentationEnd = facts.presentationEnd,
        trimmedDelay = facts.trimmedDelay,
    )
}

suspend fun readOriginalAudioTrack(context: Context, source: Uri): SourceAudioTrack? {
    val formats = readTrackFormats(context, source)
    val index = formats.indexOfFirst { it.trackFormat() is TrackFormat.Audio }.takeIf { it >= 0 } ?: return null
    val samples = readFileTracks(context, source, listOf(index)).single().samples
    return sourceAudioTrack(context, source, index, formats[index], samples, readSourceContainer(context, source))
}

suspend fun readAddedAudioTrack(context: Context, added: AcceptedAudioInput): SourceAudioTrack {
    val uri = added.input.uri.toUri()
    val container = readSourceContainer(context, uri)
    return added.sourceTrack(audioContainerFacts(context, uri, added.trackIndex, added.format, container))
}
