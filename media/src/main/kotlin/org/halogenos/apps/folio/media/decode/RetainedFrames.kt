// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import android.media.Image
import android.media.MediaFormat
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceTime

interface RetainedFrame {
    val source: SourceTime

    val time: ResultTime

    val format: MediaFormat

    suspend fun renderAtTime()

    suspend fun <R> readImage(read: (Image) -> R): R
}

interface RetainedFrames {
    val decoder: String

    suspend fun next(): RetainedFrame?
}

interface RetainedDecoding {
    val imageDecoder: String?

    val surfaceDecoder: String?

    suspend fun <T> decode(output: DecoderOutput, block: suspend (RetainedFrames) -> T): T
}
