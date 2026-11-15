// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import android.content.Context
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.media.MimeType
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.edit.video.BitRate
import org.halogenos.apps.folio.edit.video.OtherContent
import org.halogenos.apps.folio.edit.video.TrackFormat

private val TIMED_METADATA_TYPES = setOf(MimeType("application/octet-stream"))
private val SUBTITLE_TYPES = setOf(MimeType("application/x-subrip"))
private const val TEXT_GROUP = "text"

fun MediaFormat.trackFormat(): TrackFormat {
    val mime = MimeType(checkNotNull(getString(MediaFormat.KEY_MIME)) { "A track names its type" })
    val duration = longOrNull(MediaFormat.KEY_DURATION)?.takeIf { it >= 0 }?.let(::MediaDuration)
    val bitRate = intOrNull(MediaFormat.KEY_BIT_RATE)?.takeIf { it > 0 }?.let { BitRate(it.toLong()) }
    return when (TrackKind.of(this)) {
        TrackKind.VIDEO -> videoFormat()
        TrackKind.AUDIO -> TrackFormat.Audio(
            mime,
            duration,
            bitRate,
            sampleRate = getInteger(MediaFormat.KEY_SAMPLE_RATE),
            channelCount = getInteger(MediaFormat.KEY_CHANNEL_COUNT),
        )
        null -> TrackFormat.Other(mime, duration, bitRate, otherContent(mime))
    }
}

suspend fun readTrackFormats(context: Context, source: Uri): List<MediaFormat> = withContext(Dispatchers.IO) {
    withExtractor(context, source) { extractor -> (0 until extractor.trackCount).map(extractor::getTrackFormat) }
}

private fun otherContent(mime: MimeType): OtherContent = when {
    mime in TIMED_METADATA_TYPES -> OtherContent.TIMED_METADATA
    mime.group == TEXT_GROUP || mime in SUBTITLE_TYPES -> OtherContent.SUBTITLES
    else -> OtherContent.UNKNOWN
}
