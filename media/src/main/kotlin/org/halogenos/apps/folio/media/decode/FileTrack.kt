// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.video.TrackSamples

class FileTrack(val index: Int, val format: MediaFormat, val samples: TrackSamples) {
    val mime: String get() = checkNotNull(format.getString(MediaFormat.KEY_MIME)) { "Track $index has no MIME type" }

    val kind: TrackKind? get() = TrackKind.of(format)
}

fun interface SampleReached {
    fun reached(track: Int, timeUs: Long)
}

suspend fun readFileTracks(
    context: Context,
    source: Uri,
    tracks: List<Int>,
    reached: SampleReached = SampleReached { _, _ -> },
): List<FileTrack> = withContext(Dispatchers.IO) {
    withExtractor(context, source) { extractor ->
        val samples = extractor.readSamples(tracks, reached)
        tracks.map { FileTrack(it, extractor.getTrackFormat(it), samples.getValue(it)) }
    }
}

internal suspend fun MediaExtractor.readSamples(tracks: List<Int>, reached: SampleReached): Map<Int, TrackSamples> {
    val builders = tracks.associateWith { TrackSamples.Builder() }
    tracks.forEach { selectTrack(it) }
    while (sampleTrackIndex >= 0) {
        currentCoroutineContext().ensureActive()
        val track = sampleTrackIndex
        val timeUs = sampleTime
        val flags = sampleFlags
        builders.getValue(track).add(
            timeUs,
            Math.toIntExact(sampleSize),
            sync = flags and MediaExtractor.SAMPLE_FLAG_SYNC != 0,
            encrypted = flags and MediaExtractor.SAMPLE_FLAG_ENCRYPTED != 0,
        )
        reached.reached(track, timeUs)
        advance()
    }
    return builders.mapValues { it.value.build() }
}
