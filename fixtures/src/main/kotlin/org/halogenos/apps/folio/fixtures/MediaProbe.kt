// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.fixtures

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal enum class PictureType {
    @SerialName("I")
    INTRA,

    @SerialName("P")
    PREDICTED,

    @SerialName("B")
    BIDIRECTIONAL,
}

@Serializable
internal data class ProbedFrame(
    @SerialName("key_frame") private val keyFrameFlag: Int,
    @SerialName("pict_type") val pictureType: PictureType,
    @SerialName("best_effort_timestamp_time") private val timestamp: String,
) {
    val keyFrame: Boolean get() = keyFrameFlag == 1

    val timeSeconds: Double get() = timestamp.toDouble()
}

@Serializable
internal data class ProbedFrames(val frames: List<ProbedFrame>)

@Serializable
internal data class ProbedSideData(val rotation: Int? = null)

@Serializable
internal data class ProbedStream(
    @SerialName("codec_name") val codecName: String? = null,
    @SerialName("sample_rate") val sampleRate: String? = null,
    @SerialName("side_data_list") val sideData: List<ProbedSideData> = emptyList(),
)

@Serializable
internal data class ProbedStreams(val streams: List<ProbedStream>)

internal val probeJson = Json { ignoreUnknownKeys = true }
