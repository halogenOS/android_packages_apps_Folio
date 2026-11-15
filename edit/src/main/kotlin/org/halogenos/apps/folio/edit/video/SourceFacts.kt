// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.video

import java.time.Instant
import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.core.video.TrackSamples
import org.halogenos.apps.folio.edit.strictJson

@Serializable
@JvmInline
value class SourceIdentity(val value: String) {
    init {
        require(value.isNotEmpty()) { "A source identity cannot be empty" }
    }

    companion object {
        fun of(input: InputRef): SourceIdentity {
            val byDigest = input.digest != null
            val parts = InputIdentity(
                input.uri,
                input.digest,
                input.size.takeUnless { byDigest },
                input.modified.takeUnless { byDigest },
            )
            return SourceIdentity(strictJson.encodeToString(InputIdentity.serializer(), parts))
        }
    }
}

@Serializable
private data class InputIdentity(
    val uri: ContentUri,
    val digest: String?,
    val size: Long?,
    @Serializable(with = EpochMillisecondSerializer::class) val modified: Instant?,
)

enum class AudioEditBlocker {
    NO_TRACK,
    SEVERAL_TRACKS,
}

data class SourceTrack(val format: TrackFormat, val samples: TrackSamples)

data class SourceFacts(
    val identity: SourceIdentity,
    val assetLength: Long?,
    val tracks: List<SourceTrack>,
    private val containerVideo: TrackFormat.Video? = null,
) {
    val videoIndex: Int = tracks.indexOfFirst { it.format is TrackFormat.Video }

    val video: TrackFormat.Video =
        requireNotNull(tracks.getOrNull(videoIndex)?.format as? TrackFormat.Video) { "Source without a video track" }

    val duration: MediaDuration = requireNotNull(video.duration) { "Video track without a duration" }

    init {
        require(assetLength == null || assetLength >= 0) { "A file length cannot be negative" }
        require(!duration.isZero) { "A video needs a duration" }
    }

    val end: SourceTime get() = SourceTime.START + duration

    val frames: FrameIndex = tracks[videoIndex].samples.let {
        FrameIndex.of(it.times.toLongArray(), presentationEnd = end, syncTimes = it.syncTimes.toLongArray())
    }

    val audio: List<TrackFormat.Audio> = tracks.mapNotNull { it.format as? TrackFormat.Audio }

    val hasAudio: Boolean get() = audio.isNotEmpty()

    fun audioEditBlocker(): AudioEditBlocker? = when {
        audio.isEmpty() -> AudioEditBlocker.NO_TRACK
        audio.size > 1 -> AudioEditBlocker.SEVERAL_TRACKS
        else -> null
    }

    val saveBlocker: UnsupportedContent? =
        if (tracks.any { it.samples.encrypted }) UnsupportedContent.ENCRYPTED
        else tracks.firstNotNullOfOrNull { (it.format as? TrackFormat.Other)?.content?.saveBlocker }

    fun matches(assetLength: Long?, formats: List<TrackFormat>): Boolean =
        assetLength == this.assetLength &&
            formats == tracks.mapIndexed { index, track ->
                if (index == videoIndex) containerVideo ?: track.format else track.format
            }

    fun withDecodedVideo(format: TrackFormat.Video): SourceFacts =
        copy(
            tracks = tracks.mapIndexed { index, track ->
                if (index == videoIndex) track.copy(format = format) else track
            },
            containerVideo = containerVideo ?: video,
        )
}
