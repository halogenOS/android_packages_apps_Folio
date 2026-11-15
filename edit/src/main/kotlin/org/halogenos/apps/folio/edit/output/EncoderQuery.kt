// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.output

import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.video.ColorTransfer
import org.halogenos.apps.folio.edit.video.DecodedLayout
import org.halogenos.apps.folio.edit.video.FrameRate
import org.halogenos.apps.folio.edit.video.SdrConversion
import org.halogenos.apps.folio.edit.video.VideoCodec
import org.halogenos.apps.folio.edit.video.conversionWhenRendered

internal class EncoderChoice(
    val codec: VideoCodec,
    val shortSide: ShortSide?,
    candidates: List<Pair<AvailableEncoder, FramedOutput>>,
) {
    val geometry: OutputGeometry = candidates.first().second.geometry

    val encoders: List<AvailableEncoder> =
        candidates.filter { it.second.geometry.frame == geometry.frame }.map { it.first }
}

internal class EncoderQuery(private val conditions: OutputConditions, private val rate: FrameRate) {
    private val video = conditions.facts.video
    private val decodesEightBitSdr = video.layout == DecodedLayout.SDR_EIGHT_BIT_420
    private val convertsToSdr = video.conversionWhenRendered != SdrConversion.NONE

    fun refusal(framed: FramedOutput): RenderRefusal? {
        if (!framed.rendersPixels) return null
        val graphics = when (val check = conditions.graphics) {
            is GraphicsCheck.Available -> check.capacity
            GraphicsCheck.Failed -> return RenderRefusal.GRAPHICS_CHECK_FAILED
        }
        val frame = framed.geometry.frame
        return when {
            !decodesEightBitSdr && !convertsToSdr -> RenderRefusal.UNREADABLE_LAYOUT
            !video.size.hasEvenSides || !frame.hasEvenSides -> RenderRefusal.ODD_SIDES
            !graphics.fits(maxOf(video.size, frame, compareBy(PixelSize::pixels))) -> RenderRefusal.PAST_GRAPHICS_LIMIT
            else -> null
        }
    }

    fun choose(codec: VideoCodec, shortSide: ShortSide?, hardwareOnly: Boolean): EncoderChoice? {
        val candidates = conditions.caps.encoders(codec)
            .filter { it.hardware || !hardwareOnly }
            .mapNotNull { encoder ->
                conditions.framing.framed(shortSide, encoder.alignment)
                    .takeIf { refusal(it) == null && writes(encoder, it) }
                    ?.let { encoder to it }
            }
        return candidates.takeIf { it.isNotEmpty() }?.let { EncoderChoice(codec, shortSide, it) }
    }

    private fun writes(encoder: AvailableEncoder, framed: FramedOutput): Boolean {
        val transfer = if (framed.rendersPixels && convertsToSdr) ColorTransfer.SDR_VIDEO else video.color.transfer
        val frame = framed.geometry.frame
        return encoder.codec.carries(transfer) && encoder.writesProfileFor(transfer) &&
            inputs(framed).any { input ->
                conditions.caps.supports(encoder, frame, rate, input) && usable(encoder, frame, input)
            }
    }

    private fun inputs(framed: FramedOutput): Set<EncoderInput> =
        when {
            framed.rendersPixels -> setOf(EncoderInput.SURFACE, EncoderInput.FLEXIBLE_YUV)
            decodesEightBitSdr -> setOf(EncoderInput.FLEXIBLE_YUV)
            else -> setOf(EncoderInput.SURFACE)
        }

    private fun usable(encoder: AvailableEncoder, frame: PixelSize, input: EncoderInput): Boolean =
        (listOf(ProfileChoice.Default) + encoder.profiles.map(ProfileChoice::Specific)).any { profile ->
            conditions.caps.isUsable(encoder, profile, ShortSide.of(frame), input)
        }
}
