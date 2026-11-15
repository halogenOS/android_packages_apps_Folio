// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.save

import android.text.format.Formatter
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import kotlin.math.ceil
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.edit.output.OutputRemedy
import org.halogenos.apps.folio.edit.video.UnsupportedContent
import org.halogenos.apps.folio.edit.video.VideoCodec
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.output.OutputSummary
import org.halogenos.apps.folio.videoeditor.tools.SaveBadge
import org.halogenos.apps.folio.videoeditor.tools.SaveNote
import org.halogenos.apps.folio.videoeditor.tools.text

@Composable
internal fun UnsupportedContent.text(): String = stringResource(
    when (this) {
        UnsupportedContent.ENCRYPTED -> R.string.video_save_source_encrypted
        UnsupportedContent.SUBTITLES -> R.string.video_save_source_subtitles
        UnsupportedContent.OTHER_TRACK -> R.string.video_save_source_other_track
    },
)

@get:StringRes
internal val VideoCodec.label: Int
    get() = when (this) {
        VideoCodec.AVC -> R.string.video_codec_avc
        VideoCodec.HEVC -> R.string.video_codec_hevc
        VideoCodec.AV1 -> R.string.video_codec_av1
        VideoCodec.VP9 -> R.string.video_codec_vp9
        VideoCodec.MPEG4 -> R.string.video_codec_mpeg4
        VideoCodec.H263 -> R.string.video_codec_h263
    }

@Composable
internal fun SaveBlocker.text(): String = when (this) {
    is SaveBlocker.Source -> content.text()
    is SaveBlocker.AnotherExport -> stringResource(R.string.video_save_another_running, progress.percent)
    is SaveBlocker.Tool -> reason.text()
}

@Composable
internal fun SaveAvailability.text(): String? = when (this) {
    SaveAvailability.Allowed -> null
    is SaveAvailability.Blocked -> blockers.first().text()
}

@Composable
internal fun SaveSheetModel.blockText(): String? = when (block) {
    null -> null
    SaveBlock.HELD -> availability.text()
    SaveBlock.STORAGE_SHORT -> stringResource(R.string.video_save_storage_low)
    SaveBlock.UNSUPPORTED_OUTPUT -> stringResource(R.string.video_save_unsupported_combination)
    SaveBlock.RESOLVING -> stringResource(R.string.video_save_resolving)
}

@Composable
internal fun OutputSummary.sizeAndRate(): String = frameRate
    ?.let { stringResource(R.string.video_save_size_and_rate, shortSide.pixels, it.perSecond) }
    ?: stringResource(R.string.video_save_size, shortSide.pixels)

@Composable
internal fun OutputSummary.codecText(): String =
    stringResource(codec?.label ?: R.string.video_save_codec_unknown)

@Composable
internal fun OutputRemedy.label(): String = when (this) {
    OutputRemedy.SoftwareEncoder -> stringResource(R.string.video_save_remedy_software)
    is OutputRemedy.FrameRateCap -> stringResource(R.string.video_save_remedy_frame_rate, cap.perSecond)
    is OutputRemedy.Size -> stringResource(R.string.video_save_remedy_short_side, shortSide.pixels)
}

@Composable
internal fun ByteSize.text(): String = Formatter.formatShortFileSize(LocalContext.current, bytes)

@Composable
internal fun Duration.minutesText(): String {
    val minutes = ceil(this / 1.minutes).toInt().coerceAtLeast(1)
    return pluralStringResource(R.plurals.video_save_estimated_minutes, minutes, minutes)
}

internal enum class EditorSaveNote(@param:StringRes private val text: Int) : SaveNote {
    ORIGINAL_FORMAT(R.string.video_save_original_note),
    ;

    @Composable
    override fun text() = stringResource(text)
}

internal enum class EditorSaveBadge(@param:StringRes private val text: Int) : SaveBadge {
    PREVIEW_WITHOUT_EFFECTS(R.string.video_save_preview_without_effects),
    HDR_CONVERSION(R.string.video_save_hdr_conversion),
    ;

    @Composable
    override fun text() = stringResource(text)
}
