// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.codec

import android.media.MediaCodecInfo.CodecProfileLevel
import org.halogenos.apps.folio.edit.output.EncoderProfile
import org.halogenos.apps.folio.edit.output.ProfileDepth
import org.halogenos.apps.folio.edit.video.VideoCodec

data class CodecProfile(val codec: VideoCodec, override val value: Int) : EncoderProfile {
    private val known: KnownProfile? get() = knownProfiles.firstOrNull { it.profile == this }

    override val depth: ProfileDepth get() = known?.depth ?: ProfileDepth.OTHER

    infix fun writesAs(other: CodecProfile): Boolean = family == other.family

    private val family: CodecProfile get() = known?.family ?: this

    companion object {
        fun preferred(codec: VideoCodec, depth: ProfileDepth): CodecProfile? =
            knownProfiles.firstOrNull { it.preferred && it.profile.codec == codec && it.depth == depth }?.profile
    }
}

private class KnownProfile(
    codec: VideoCodec,
    value: Int,
    val depth: ProfileDepth,
    val preferred: Boolean = false,
    familyValue: Int = value,
) {
    val profile = CodecProfile(codec, value)
    val family = CodecProfile(codec, familyValue)
}

private val knownProfiles = listOf(
    KnownProfile(VideoCodec.AVC, CodecProfileLevel.AVCProfileBaseline, ProfileDepth.EIGHT_BIT_420),
    KnownProfile(
        VideoCodec.AVC,
        CodecProfileLevel.AVCProfileConstrainedBaseline,
        ProfileDepth.EIGHT_BIT_420,
        familyValue = CodecProfileLevel.AVCProfileBaseline,
    ),
    KnownProfile(VideoCodec.AVC, CodecProfileLevel.AVCProfileMain, ProfileDepth.EIGHT_BIT_420),
    KnownProfile(VideoCodec.AVC, CodecProfileLevel.AVCProfileHigh, ProfileDepth.EIGHT_BIT_420, preferred = true),
    KnownProfile(
        VideoCodec.AVC,
        CodecProfileLevel.AVCProfileConstrainedHigh,
        ProfileDepth.EIGHT_BIT_420,
        familyValue = CodecProfileLevel.AVCProfileHigh,
    ),
    KnownProfile(VideoCodec.HEVC, CodecProfileLevel.HEVCProfileMain, ProfileDepth.EIGHT_BIT_420, preferred = true),
    KnownProfile(VideoCodec.HEVC, CodecProfileLevel.HEVCProfileMain10, ProfileDepth.TEN_BIT_420, preferred = true),
    KnownProfile(VideoCodec.AV1, CodecProfileLevel.AV1ProfileMain8, ProfileDepth.EIGHT_BIT_420, preferred = true),
    KnownProfile(VideoCodec.AV1, CodecProfileLevel.AV1ProfileMain10, ProfileDepth.TEN_BIT_420, preferred = true),
    KnownProfile(VideoCodec.VP9, CodecProfileLevel.VP9Profile0, ProfileDepth.EIGHT_BIT_420, preferred = true),
    KnownProfile(VideoCodec.VP9, CodecProfileLevel.VP9Profile2, ProfileDepth.TEN_BIT_420, preferred = true),
    KnownProfile(VideoCodec.VP9, CodecProfileLevel.VP9Profile3, ProfileDepth.TEN_BIT_420),
)
