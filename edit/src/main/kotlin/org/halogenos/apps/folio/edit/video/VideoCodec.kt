// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.video

enum class VideoCodec(
    val keptInMp4: Boolean,
    val carriesHdr: Boolean,
    val relativeBitrate: Double,
    val limitedPlayback: Boolean,
) {
    AVC(keptInMp4 = true, carriesHdr = false, relativeBitrate = 1.0, limitedPlayback = false),
    HEVC(keptInMp4 = true, carriesHdr = true, relativeBitrate = 0.7, limitedPlayback = true),
    AV1(keptInMp4 = true, carriesHdr = true, relativeBitrate = 0.6, limitedPlayback = true),
    VP9(keptInMp4 = false, carriesHdr = true, relativeBitrate = 1.0, limitedPlayback = false),
    MPEG4(keptInMp4 = true, carriesHdr = false, relativeBitrate = 1.0, limitedPlayback = false),
    H263(keptInMp4 = true, carriesHdr = false, relativeBitrate = 1.0, limitedPlayback = false),
    ;

    val encodedForMp4: VideoCodec get() = if (keptInMp4) this else AVC

    fun carries(transfer: ColorTransfer): Boolean = carriesHdr || !transfer.hdr
}
