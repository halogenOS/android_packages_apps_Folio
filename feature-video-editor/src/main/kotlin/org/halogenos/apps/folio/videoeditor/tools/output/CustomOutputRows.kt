// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.output

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import org.halogenos.apps.folio.edit.output.CodecChoice
import org.halogenos.apps.folio.edit.output.OutputAdjustment
import org.halogenos.apps.folio.edit.output.OutputPreset
import org.halogenos.apps.folio.edit.output.OutputResolution
import org.halogenos.apps.folio.edit.output.ShortSide
import org.halogenos.apps.folio.edit.output.UpscaleFilter
import org.halogenos.apps.folio.edit.video.BitRate
import org.halogenos.apps.folio.edit.video.FrameRate
import org.halogenos.apps.folio.edit.video.VideoCodec
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.design.ChipStrip
import org.halogenos.apps.folio.videoeditor.design.ControlBehavior
import org.halogenos.apps.folio.videoeditor.design.EditorChip
import org.halogenos.apps.folio.videoeditor.design.EditorColors
import org.halogenos.apps.folio.videoeditor.design.EditorSpacing
import org.halogenos.apps.folio.videoeditor.design.EditorType
import org.halogenos.apps.folio.videoeditor.design.InfoLine
import org.halogenos.apps.folio.videoeditor.save.label
import org.halogenos.apps.folio.videoeditor.tools.ToolHost

@Composable
internal fun CustomOutputRows(host: ToolHost, writable: OutputResolution.Writable, resolving: Boolean) {
    val preset by host.output.collectAsState()
    val custom = preset as? OutputPreset.Custom
    val change = custom?.let { CustomOutputControls(it, writable, enabled = !resolving, host::setOutput) }
    Column(Modifier.fillMaxWidth()) {
        change?.SizeChoices()
        change?.CodecChoices(host.facts.video.codec)
        OutputNotes(writable, preset)
        change?.BitrateControl()
        change?.FrameRateChoices()
        change?.AudioChoices()
    }
}

internal class CustomOutputControls(
    val custom: OutputPreset.Custom,
    val writable: OutputResolution.Writable,
    val enabled: Boolean,
    val apply: (OutputPreset.Custom) -> Unit,
) {
    val settings get() = writable.output.settings
}

@Composable
private fun CustomOutputControls.SizeChoices() {
    val original = writable.originalShortSide
    val standard = writable.shortSideChoices.filter { it == null || it <= original }
    val larger = writable.shortSideChoices.filter { it != null && it > original }
    val selected = settings.shortSide
    val choose = { shortSide: ShortSide? -> apply(custom.copy(shortSide = shortSide)) }
    if (standard.size > 1 || larger.isNotEmpty()) {
        OutputChoices(R.string.video_save_resolution, standard, selected, enabled, { shortSideText(it) }, choose)
    }
    if (larger.isNotEmpty()) {
        OutputChoices(R.string.video_save_upscale, larger, selected, enabled, { shortSideText(it) }, choose)
    }
    if (selected != null && selected > original) {
        OutputChoices(R.string.video_save_upscale_filter, UpscaleFilter.entries, settings.upscale, enabled, {
            stringResource(it.label)
        }) { apply(custom.copy(upscale = it)) }
        OutputNote(stringResource(R.string.video_save_upscale_note))
    }
}

@Composable
private fun CustomOutputControls.CodecChoices(source: VideoCodec?) {
    OutputChoices(
        R.string.video_save_format,
        writable.codecChoices,
        CodecChoice.of(settings.codec, source),
        enabled,
        { stringResource(it.label) },
    ) { apply(custom.copy(codec = it)) }
}

@Composable
private fun CustomOutputControls.FrameRateChoices() {
    if (writable.frameRateCapChoices.isEmpty()) return
    OutputChoices(
        R.string.video_save_frame_rate,
        listOf(null) + writable.frameRateCapChoices,
        settings.fpsCap,
        enabled,
        { frameRateCapText(it) },
    ) { apply(custom.copy(fpsCap = it)) }
}

@Composable
private fun CustomOutputControls.AudioChoices() {
    if (writable.audioBitrateChoices.isEmpty()) return
    OutputChoices(
        R.string.video_save_audio_quality,
        listOf(null) + writable.audioBitrateChoices,
        settings.audioBitrate,
        enabled,
        { rate -> rate?.let { kilobitsText(it) } ?: stringResource(R.string.video_save_original) },
    ) { apply(custom.copy(audioBitrate = it)) }
}

@Composable
private fun OutputNotes(writable: OutputResolution.Writable, preset: OutputPreset) {
    val adjustments = writable.adjustments
    if (writable.output.softwareOnly) OutputNote(stringResource(R.string.video_save_software_only))
    if (writable.output.settings.codec.limitedPlayback) {
        OutputNote(stringResource(R.string.video_save_compatibility))
    }
    if (OutputAdjustment.CodecChanged in adjustments) {
        OutputNote(stringResource(preset.preferredCodecs.first().unavailableReason))
    }
    if (adjustments.any { it is OutputAdjustment.SizeRefused || it == OutputAdjustment.SizeUnsupported }) {
        OutputNote(stringResource(R.string.video_save_size_adjusted))
    }
}

@Composable
private fun <T> OutputChoices(
    @StringRes heading: Int,
    choices: List<T>,
    selected: T,
    enabled: Boolean,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().padding(top = EditorSpacing.Gap),
        verticalArrangement = Arrangement.spacedBy(EditorSpacing.Unit),
    ) {
        Text(
            stringResource(heading),
            Modifier.padding(horizontal = EditorSpacing.Margin),
            style = EditorType.Label,
            color = EditorColors.contentVariant,
        )
        ChipStrip(choices, selected = selected) { choice ->
            EditorChip(
                label(choice),
                { onSelect(choice) },
                behavior = ControlBehavior.Choice(choice == selected),
                enabled = enabled,
            )
        }
    }
}

@Composable
internal fun OutputNote(text: String) {
    InfoLine(text, Modifier.padding(start = EditorSpacing.Margin, end = EditorSpacing.Margin, top = EditorSpacing.Gap))
}

@Composable
private fun shortSideText(shortSide: ShortSide?): String =
    shortSide?.let { stringResource(R.string.video_save_short_side, it.pixels) }
        ?: stringResource(R.string.video_save_original_size)

@Composable
private fun frameRateCapText(cap: FrameRate?): String =
    cap?.let { pluralStringResource(R.plurals.video_save_frames_per_second, it.perSecond, it.perSecond) }
        ?: stringResource(R.string.video_save_original)

@Composable
private fun kilobitsText(rate: BitRate): String {
    val kbps = Math.toIntExact(rate.wholeKbps)
    return pluralStringResource(R.plurals.video_save_kilobits_per_second, kbps, kbps)
}

@get:StringRes
private val UpscaleFilter.label: Int
    get() = when (this) {
        UpscaleFilter.STANDARD -> R.string.video_save_upscale_standard
        UpscaleFilter.SHARPER -> R.string.video_save_upscale_sharper
    }

@get:StringRes
private val CodecChoice.label: Int
    get() = codec?.label ?: R.string.video_save_codec_same

@get:StringRes
private val CodecChoice.unavailableReason: Int
    get() = when (this) {
        CodecChoice.SAME -> R.string.video_save_source_codec_unavailable
        CodecChoice.AVC -> R.string.video_save_avc_unavailable
        CodecChoice.HEVC -> R.string.video_save_hevc_unavailable
        CodecChoice.AV1 -> R.string.video_save_av1_unavailable
    }
