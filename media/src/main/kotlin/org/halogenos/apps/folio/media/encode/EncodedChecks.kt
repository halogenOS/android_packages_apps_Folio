// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.encode

import android.media.MediaFormat
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.media.codec.CodecProfile
import org.halogenos.apps.folio.media.decode.ContentDifference
import org.halogenos.apps.folio.media.decode.contentDifferenceTo
import org.halogenos.apps.folio.media.decode.intOrNull
import org.halogenos.apps.folio.media.decode.videoFormat

sealed interface EncodedDifference {
    data class Content(val difference: ContentDifference) : EncodedDifference

    data object DecodedLayout : EncodedDifference

    data object SelectedProfile : EncodedDifference

    data object FrameTimes : EncodedDifference

    data object HdrMetadataInSdrPlanes : EncodedDifference
}

class EncodedVideoMismatch(val difference: EncodedDifference) :
    Exception("The encoded video differs from its content in $difference")

internal fun checkEncoded(
    content: MediaFormat,
    candidate: EncoderCandidate,
    encoded: EncodedVideo,
    expected: List<ResultTime>,
) {
    val difference = content.contentDifferenceTo(encoded.format)?.let(EncodedDifference::Content)
        ?: EncodedDifference.DecodedLayout.takeUnless { keepsDecodedSamples(content, encoded.format) }
        ?: EncodedDifference.SelectedProfile.takeUnless { keepsSelectedProfile(candidate.profile, encoded.format) }
        ?: EncodedDifference.FrameTimes.takeIf { encoded.times != expected }
    difference?.let { throw EncodedVideoMismatch(it) }
}

internal fun checkSdrPlanes(decoded: MediaFormat) {
    val metadata = listOf(MediaFormat.KEY_HDR_STATIC_INFO, MediaFormat.KEY_HDR10_PLUS_INFO)
    if (metadata.any { decoded.getByteBuffer(it)?.hasRemaining() == true }) {
        throw EncodedVideoMismatch(EncodedDifference.HdrMetadataInSdrPlanes)
    }
}

private fun keepsDecodedSamples(source: MediaFormat, result: MediaFormat): Boolean {
    val profile = source.intOrNull(MediaFormat.KEY_PROFILE) ?: return true
    val before = source.videoFormat()
    val after = result.videoFormat()
    return before.codec == after.codec && profile == result.intOrNull(MediaFormat.KEY_PROFILE) ||
        before.layout != null && before.layout == after.layout
}

private fun keepsSelectedProfile(selected: CodecProfile?, result: MediaFormat): Boolean {
    selected ?: return true
    val written = result.intOrNull(MediaFormat.KEY_PROFILE) ?: return false
    return result.videoFormat().codec == selected.codec && CodecProfile(selected.codec, written) writesAs selected
}
