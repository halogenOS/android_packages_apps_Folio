// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.progress

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.edit.output.ShortSide
import org.halogenos.apps.folio.media.encode.EncodeTransport

@Serializable
enum class ExportSizeBucket(private val largest: ShortSide?) {
    @SerialName("480")
    UP_TO_480(ShortSide(480)),

    @SerialName("720")
    UP_TO_720(ShortSide(720)),

    @SerialName("1080")
    UP_TO_1080(ShortSide(1_080)),

    @SerialName("1440")
    UP_TO_1440(ShortSide(1_440)),

    @SerialName("2160")
    UP_TO_2160(ShortSide(2_160)),

    @SerialName("larger")
    ABOVE_2160(largest = null),
    ;

    companion object {
        fun of(side: ShortSide): ExportSizeBucket =
            entries.filter { bucket -> bucket.largest?.let { side <= it } ?: true }
                .minWith(compareBy(nullsLast<ShortSide>()) { it.largest })
    }
}

@Serializable
sealed interface ExportWorkload {
    val size: ExportSizeBucket

    @Serializable
    @SerialName("copy")
    data class Copied(override val size: ExportSizeBucket) : ExportWorkload {
        constructor(side: ShortSide) : this(ExportSizeBucket.of(side))
    }

    @Serializable
    @SerialName("remux")
    data class Remuxed(override val size: ExportSizeBucket) : ExportWorkload {
        constructor(side: ShortSide) : this(ExportSizeBucket.of(side))
    }

    @Serializable
    @SerialName("encode")
    data class Encoded(val transport: EncodeTransport, val encoder: String, override val size: ExportSizeBucket) :
        ExportWorkload {
        constructor(transport: EncodeTransport, encoder: String, side: ShortSide) :
            this(transport, encoder, ExportSizeBucket.of(side))

        init {
            require(encoder.isNotBlank()) { "An encoder has a name" }
        }
    }

    @Serializable
    @SerialName("audio")
    data class AudioEncoded(val encoder: String, override val size: ExportSizeBucket) : ExportWorkload {
        constructor(encoder: String, side: ShortSide) : this(encoder, ExportSizeBucket.of(side))

        init {
            require(encoder.isNotBlank()) { "An encoder has a name" }
        }
    }
}
