// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.video

import android.net.Uri
import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.edit.video.TrackFormat
import org.halogenos.apps.folio.media.audio.source.SourceAudioTrack
import org.halogenos.apps.folio.media.decode.DeviceDecoder

class PreviewSource(
    val uri: Uri,
    val frames: FrameIndex,
    val video: TrackFormat.Video,
    val decoder: DeviceDecoder,
    val audio: SourceAudioTrack?,
)
