// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.output

import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.video.BitRate
import org.halogenos.apps.folio.edit.video.CutPlan
import org.halogenos.apps.folio.edit.video.VideoCodec
import org.halogenos.apps.folio.edit.video.nominalRate

object OutputResolver {
    fun resolve(preset: OutputPreset, conditions: OutputConditions): OutputResolution =
        OutputRequest(conditions).resolve(preset)

    private class OutputRequest(private val conditions: OutputConditions) {
        private val facts = conditions.facts
        private val sourceCodec = facts.video.codec
        private val sourceShortSide =
            ShortSide.of(conditions.framing.framed(shortSide = null, FrameAlignment.EVEN).geometry.content)
        private val nominalRate = facts.frames.nominalRate(CutPlan(listOf(SourceInterval(SourceTime.START, facts.end))))
        private val audioBitrateLimit = facts.audio.minOfOrNull { AacBitrate.maximumRequested(it.channelCount) }
        private val frameRateCapChoices = FRAME_RATE_CAP_CHOICES.filter { it < nominalRate }
        private val audioBitrateChoices =
            audioBitrateLimit?.let { limit -> AUDIO_BITRATE_CHOICES.filter { it <= limit } }.orEmpty()

        fun resolve(preset: OutputPreset): OutputResolution {
            val attempt = Attempt(preset)
            return attempt.writable
                ?: OutputResolution.Unwritable(attempt.requested, attempt.refused, remedies(attempt.requested, preset))
        }

        private fun remedies(requested: OutputPreset.Custom, preset: OutputPreset): List<OutputRemedy> {
            val rate = requested.fpsCap ?: nominalRate
            val shortSide = requested.shortSide ?: sourceShortSide
            val candidates = listOfNotNull(OutputRemedy.SoftwareEncoder.takeIf { preset.hardwareOnly }) +
                FRAME_RATE_CAP_CHOICES.filter { it < rate }.map(OutputRemedy::FrameRateCap) +
                ShortSide.CHOICES.filter { it < shortSide }.sortedDescending().map(OutputRemedy::Size)
            return candidates.filter { remedy ->
                Attempt(remedy.applyTo(requested)).writable?.output?.settings?.let(remedy::isIn) ?: false
            }
        }

        private inner class Attempt(private val preset: OutputPreset) {
            private val fpsCap = preset.fpsCap?.takeIf { it < nominalRate }
            private val rate = fpsCap ?: nominalRate
            private val query = EncoderQuery(conditions, rate)
            private val wanted = preset.requestedShortSide(sourceShortSide)
            private val refusal = wanted?.let { query.refusal(conditions.framing.framed(it, FrameAlignment.EVEN)) }
            private val shortSide = wanted.takeIf { refusal == null }
            private val sizes = sizeChoices(shortSide)
            private val desired = preset.preferredCodecs.map { it.resolve(sourceCodec) }.let { codecs ->
                codecs.firstOrNull { query.choose(it, sizes.first(), preset.hardwareOnly) != null } ?: codecs.last()
            }

            val requested: OutputPreset.Custom = preset.asCustom(CodecChoice.of(desired, sourceCodec), wanted)
            val refused: Set<OutputAdjustment> = setOfNotNull(refusal?.let(OutputAdjustment::SizeRefused))
            val writable: OutputResolution.Writable? = select()?.let(::writableWith)

            private fun select(): EncoderChoice? {
                val fallbacks = preset.fallbackCodecs.map { it.resolve(sourceCodec) }.distinct()
                return sizes.firstNotNullOfOrNull { query.choose(desired, it, preset.hardwareOnly) }
                    ?: sizes.firstNotNullOfOrNull { size ->
                        fallbacks.firstNotNullOfOrNull { query.choose(it, size, preset.hardwareOnly) }
                    }
            }

            private fun writableWith(selected: EncoderChoice): OutputResolution.Writable {
                val encoder = selected.encoders.first()
                val frame = selected.geometry.frame
                val advice = BitrateAdvice.of(facts, frame, selected.codec, encoder.bitrateRange)
                val settings = ResolvedSettings(
                    codec = selected.codec,
                    shortSide = selected.shortSide,
                    upscale = preset.upscale,
                    videoBitrate = preset.videoBitrateFor(advice, facts, frame, rate),
                    fpsCap = fpsCap,
                    audioBitrate = audioBitrate(preset.audioBitrate),
                )
                val keepsSource = CodecChoice.SAME in preset.preferredCodecs
                val codecChanged = selected.codec != desired || keepsSource && selected.codec != sourceCodec
                val requestedFrame = conditions.framing.framed(shortSide, FrameAlignment.EVEN).geometry.frame
                return OutputResolution.Writable(
                    ResolvedOutput(settings, encoder, alternates = selected.encoders.drop(1)),
                    selected.geometry,
                    advice,
                    codecChoices(selected.shortSide, query),
                    shortSideChoices = offeredShortSides(selected.codec, selected.shortSide, query),
                    originalShortSide = sourceShortSide,
                    frameRateCapChoices = frameRateCapChoices,
                    audioBitrateChoices = audioBitrateChoices,
                    adjustments = refused + setOfNotNull(
                        OutputAdjustment.SizeUnsupported.takeIf { frame != requestedFrame },
                        OutputAdjustment.CodecChanged.takeIf { codecChanged },
                    ),
                )
            }
        }

        private fun sizeChoices(initial: ShortSide?): List<ShortSide?> =
            if (initial == null) {
                listOf(null)
            } else {
                (listOf(initial) + (ShortSide.CHOICES + sourceShortSide).filter { it < initial }
                    .sortedDescending()).distinct()
            }

        private fun codecChoices(shortSide: ShortSide?, query: EncoderQuery): List<CodecChoice> =
            CodecChoice.entries.filter { choice ->
                val codec = choice.resolve(sourceCodec)
                val offered = choice.codec != null || codec == sourceCodec
                offered && query.choose(codec, shortSide, hardwareOnly = false) != null
            }

        private fun offeredShortSides(codec: VideoCodec, selected: ShortSide?, query: EncoderQuery): List<ShortSide?> {
            val presets =
                (ShortSide.CHOICES + listOfNotNull(selected)).distinct().filter { it != sourceShortSide }.sorted()
            return (listOf(null) + presets).filter { query.choose(codec, it, hardwareOnly = false) != null }
        }

        private fun audioBitrate(requested: BitRate?): BitRate? {
            requested ?: return null
            val maximum = audioBitrateLimit ?: return null
            return requested.coerceAtMost(maximum)
        }
    }
}
