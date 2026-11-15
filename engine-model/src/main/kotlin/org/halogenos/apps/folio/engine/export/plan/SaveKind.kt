// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.plan

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.core.media.MimeType

enum class ResultContainer(val mime: MimeType, val extension: String, val keepsVideo: Boolean) {
    MP4_VIDEO(MimeType("video/mp4"), extension = "mp4", keepsVideo = true),
    MP4_AUDIO(MimeType("audio/mp4"), extension = "m4a", keepsVideo = false),
}

@Serializable
enum class RenderedKind(val container: ResultContainer) {
    @SerialName("video")
    VIDEO(ResultContainer.MP4_VIDEO),

    @SerialName("audio")
    AUDIO(ResultContainer.MP4_AUDIO),
}

@Serializable
sealed interface SaveKind {
    @Serializable
    @SerialName("rendered")
    data class Rendered(val kind: RenderedKind) : SaveKind

    @Serializable
    @SerialName("frame")
    data object Frame : SaveKind
}
