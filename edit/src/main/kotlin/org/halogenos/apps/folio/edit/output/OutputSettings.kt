// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.output

import kotlinx.serialization.Required
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.video.BitRate
import org.halogenos.apps.folio.edit.video.FrameRate
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.edit.video.VideoCodec

@Serializable
enum class CodecChoice(val codec: VideoCodec?) {
    @SerialName("same")
    SAME(null),

    @SerialName("avc")
    AVC(VideoCodec.AVC),

    @SerialName("hevc")
    HEVC(VideoCodec.HEVC),

    @SerialName("av1")
    AV1(VideoCodec.AV1),
    ;

    fun resolve(source: VideoCodec?): VideoCodec = codec ?: source?.encodedForMp4 ?: VideoCodec.AVC

    companion object {
        fun of(codec: VideoCodec, source: VideoCodec?): CodecChoice =
            SAME.takeIf { codec == source } ?: entries.single { it.codec == codec }
    }
}

@Serializable
enum class UpscaleFilter {
    @SerialName("standard")
    STANDARD,

    @SerialName("sharper")
    SHARPER,
}

@Serializable
@JvmInline
value class ShortSide(val pixels: Int) : Comparable<ShortSide> {
    init {
        require(pixels > 0) { "A short side is positive" }
    }

    override fun compareTo(other: ShortSide): Int = pixels.compareTo(other.pixels)

    companion object {
        val CHOICES = listOf(480, 720, 1080, 1440, 2160).map(::ShortSide)

        fun of(size: PixelSize) = ShortSide(size.shortSide)
    }
}

val FRAME_RATE_CAP_CHOICES = listOf(60, 30, 24).map(::FrameRate)

val AUDIO_BITRATE_CHOICES = listOf(128L, 192L, 256L).map(BitRate::ofKbps)

private val SMALLER_SHORT_SIDE = ShortSide(1_080)

@Serializable
sealed interface OutputPreset {
    enum class Kind {
        ORIGINAL,
        SMALLER,
        CUSTOM,
    }

    val kind: Kind
    val hardwareOnly: Boolean get() = true
    val preferredCodecs: List<CodecChoice>
    val fallbackCodecs: List<CodecChoice> get() = listOf(CodecChoice.SAME, CodecChoice.AVC)
    val upscale: UpscaleFilter get() = UpscaleFilter.STANDARD
    val fpsCap: FrameRate? get() = null
    val audioBitrate: BitRate? get() = null

    fun requestedShortSide(source: ShortSide): ShortSide?

    fun videoBitrateFor(advice: BitrateAdvice, facts: SourceFacts, frame: PixelSize, rate: FrameRate): BitRate

    fun asCustom(codec: CodecChoice, shortSide: ShortSide?): Custom = Custom(codec, shortSide)

    @Serializable
    @SerialName("original")
    data object Original : OutputPreset {
        override val kind: Kind get() = Kind.ORIGINAL
        override val preferredCodecs: List<CodecChoice> get() = listOf(CodecChoice.SAME)

        override fun requestedShortSide(source: ShortSide): ShortSide? = null

        override fun videoBitrateFor(advice: BitrateAdvice, facts: SourceFacts, frame: PixelSize, rate: FrameRate) =
            BitrateAdvice.original(facts).coerceIn(advice.range)
    }

    @Serializable
    @SerialName("smaller")
    data object Smaller : OutputPreset {
        override val kind: Kind get() = Kind.SMALLER
        override val preferredCodecs: List<CodecChoice> get() = listOf(CodecChoice.HEVC, CodecChoice.AVC)
        override val fallbackCodecs: List<CodecChoice> get() = listOf(CodecChoice.AVC)

        override fun requestedShortSide(source: ShortSide): ShortSide? =
            minOf(source, SMALLER_SHORT_SIDE).takeIf { it < source }

        override fun videoBitrateFor(advice: BitrateAdvice, facts: SourceFacts, frame: PixelSize, rate: FrameRate) =
            BitrateAdvice.smaller(facts, frame, rate, advice.range)
    }

    @Serializable
    @SerialName("custom")
    data class Custom(
        @Required val codec: CodecChoice = CodecChoice.SAME,
        @Required val shortSide: ShortSide? = null,
        @Required override val upscale: UpscaleFilter = UpscaleFilter.STANDARD,
        @Required val videoBitrate: BitRate? = null,
        @Required override val fpsCap: FrameRate? = null,
        @Required override val audioBitrate: BitRate? = null,
    ) : OutputPreset {
        override val kind: Kind get() = Kind.CUSTOM
        override val hardwareOnly: Boolean get() = false
        override val preferredCodecs: List<CodecChoice> get() = listOf(codec)

        override fun requestedShortSide(source: ShortSide): ShortSide? = shortSide.takeIf { it != source }

        override fun videoBitrateFor(advice: BitrateAdvice, facts: SourceFacts, frame: PixelSize, rate: FrameRate) =
            videoBitrate?.coerceIn(advice.range) ?: advice.recommended

        override fun asCustom(codec: CodecChoice, shortSide: ShortSide?): Custom = this
    }
}
