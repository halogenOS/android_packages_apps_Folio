// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.progress

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class ExportStage {
    @SerialName("preparing")
    PREPARING,

    @SerialName("analysis")
    ANALYSIS,

    @SerialName("video")
    VIDEO,

    @SerialName("audio")
    AUDIO,

    @SerialName("finishing")
    FINISHING,

    @SerialName("checking")
    CHECKING,

    @SerialName("saving")
    SAVING,
}

@Serializable
enum class ExportRestartReason {
    @SerialName("full-decode")
    FULL_DECODE,

    @SerialName("encoder")
    ENCODER,

    @SerialName("transport")
    TRANSPORT,

    @SerialName("remux-proof")
    REMUX_PROOF,
}

@Serializable
enum class ExportRetryReason {
    @SerialName("operating-rate")
    OPERATING_RATE,
}
