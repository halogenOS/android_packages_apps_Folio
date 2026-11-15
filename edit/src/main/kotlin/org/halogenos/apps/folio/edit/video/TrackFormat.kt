// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.video

import kotlin.math.roundToInt
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.core.media.MimeType
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.video.MediaDuration

@Serializable
enum class Rotation(val quarterTurns: Int) {
    @SerialName("0")
    DEGREES_0(0),

    @SerialName("90")
    DEGREES_90(1),

    @SerialName("180")
    DEGREES_180(2),

    @SerialName("270")
    DEGREES_270(3),
    ;

    val degrees: Int get() = quarterTurns * QUARTER_TURN_DEGREES

    val swapsAxes: Boolean get() = quarterTurns % 2 == 1

    fun turn(size: PixelSize): PixelSize = if (swapsAxes) size.transposed else size

    operator fun plus(other: Rotation): Rotation = ofQuarterTurns(quarterTurns + other.quarterTurns)

    companion object {
        private const val QUARTER_TURN_DEGREES = 90

        fun ofQuarterTurns(turns: Int): Rotation {
            val turn = Math.floorMod(turns, entries.size)
            return entries.single { it.quarterTurns == turn }
        }

        fun of(degrees: Int): Rotation {
            require(degrees % QUARTER_TURN_DEGREES == 0) { "Rotation of $degrees degrees" }
            return ofQuarterTurns(degrees / QUARTER_TURN_DEGREES)
        }
    }
}

enum class ColorStandard {
    UNSPECIFIED,
    BT709,
    BT601_PAL,
    BT601_NTSC,
    BT2020,
}

enum class ColorRange {
    UNSPECIFIED,
    FULL,
    LIMITED,
}

enum class ColorTransfer(val hdr: Boolean = false) {
    UNSPECIFIED,
    LINEAR,
    SDR_VIDEO,
    ST2084(hdr = true),
    HLG(hdr = true),
}

data class ColorDescription(
    val standard: ColorStandard = ColorStandard.UNSPECIFIED,
    val range: ColorRange = ColorRange.UNSPECIFIED,
    val transfer: ColorTransfer = ColorTransfer.UNSPECIFIED,
)

data class PixelAspect(val width: Int, val height: Int) {
    init {
        require(width > 0 && height > 0) { "A pixel aspect is positive" }
    }

    companion object {
        val SQUARE = PixelAspect(1, 1)
    }
}

enum class DecodedLayout {
    SDR_EIGHT_BIT_420,
    TEN_BIT_420,
}

sealed interface TrackFormat {
    val duration: MediaDuration?
    val bitRate: BitRate?

    data class Video(
        val codec: VideoCodec?,
        override val duration: MediaDuration?,
        override val bitRate: BitRate?,
        val size: PixelSize,
        val rotation: Rotation,
        val layout: DecodedLayout?,
        val color: ColorDescription = ColorDescription(),
        val pixelAspect: PixelAspect = PixelAspect.SQUARE,
    ) : TrackFormat {
        val width: Int get() = size.width

        val height: Int get() = size.height

        val hdr: Boolean get() = color.transfer.hdr

        val displaySize: PixelSize
            get() {
                val stretched =
                    (width.toDouble() * pixelAspect.width / pixelAspect.height).roundToInt().coerceAtLeast(1)
                return rotation.turn(PixelSize(stretched, height))
            }
    }

    data class Audio(
        val mime: MimeType,
        override val duration: MediaDuration?,
        override val bitRate: BitRate?,
        val sampleRate: Int,
        val channelCount: Int,
    ) : TrackFormat

    data class Other(
        val mime: MimeType,
        override val duration: MediaDuration?,
        override val bitRate: BitRate?,
        val content: OtherContent,
    ) : TrackFormat
}

enum class OtherContent(val saveBlocker: UnsupportedContent?) {
    TIMED_METADATA(null),
    SUBTITLES(UnsupportedContent.SUBTITLES),
    UNKNOWN(UnsupportedContent.OTHER_TRACK),
}

enum class UnsupportedContent {
    ENCRYPTED,
    SUBTITLES,
    OTHER_TRACK,
}
