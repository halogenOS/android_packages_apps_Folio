// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.encode

import android.media.MediaFormat
import java.nio.ByteBuffer
import org.halogenos.apps.folio.core.video.ResultTime

class EncodedSample(val data: ByteBuffer, val time: ResultTime, val keyframe: Boolean, val partial: Boolean)

interface EncodedSampleSink {
    fun started(format: MediaFormat)

    fun write(sample: EncodedSample)
}

fun interface TrackStaging {
    fun startOver(): EncodedSampleSink
}

class EncodedVideo(val format: MediaFormat, val times: List<ResultTime>)
