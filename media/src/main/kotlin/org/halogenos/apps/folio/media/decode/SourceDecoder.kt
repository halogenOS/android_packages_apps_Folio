// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

suspend fun FrameCodecs.decoderFor(context: Context, source: Uri): DeviceDecoder =
    withContext(Dispatchers.IO) {
        VideoTrack.open(context, source).use { track ->
            decoderFor(track.format) ?: throw DecodeFailure.Missing(track.mime)
        }
    }
