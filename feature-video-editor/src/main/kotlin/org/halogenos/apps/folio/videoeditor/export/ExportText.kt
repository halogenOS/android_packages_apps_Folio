// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.export

import android.content.Context
import android.text.format.Formatter
import androidx.annotation.StringRes
import org.halogenos.apps.folio.core.failure.FailureClass
import org.halogenos.apps.folio.engine.export.plan.ExportFailureReason
import org.halogenos.apps.folio.engine.export.plan.RenderedKind
import org.halogenos.apps.folio.engine.export.plan.SaveKind
import org.halogenos.apps.folio.engine.export.progress.ExportProgress
import org.halogenos.apps.folio.engine.export.progress.ExportStage
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.state.EditorState

@get:StringRes
val ExportStage.label: Int
    get() = when (this) {
        ExportStage.PREPARING -> R.string.export_stage_preparing
        ExportStage.ANALYSIS -> R.string.export_stage_analysis
        ExportStage.VIDEO -> R.string.export_stage_video
        ExportStage.AUDIO -> R.string.export_stage_audio
        ExportStage.FINISHING -> R.string.export_stage_finishing
        ExportStage.CHECKING -> R.string.export_stage_checking
        ExportStage.SAVING -> R.string.export_stage_saving
    }

@get:StringRes
val ExportProgress.label: Int get() = if (restarting) R.string.export_stage_restarting else stage.label

@get:StringRes
val FailureClass.message: Int
    get() = when (this) {
        FailureClass.STORAGE -> R.string.export_failed_storage
        FailureClass.ENCODER -> R.string.export_failed_encoder
        FailureClass.SOURCE_CHANGED -> R.string.export_failed_source_changed
        FailureClass.UNSUPPORTED_CONTENT -> R.string.export_failed_unsupported
        FailureClass.ADDED_AUDIO -> R.string.export_failed_added_audio
        FailureClass.INTERRUPTED -> R.string.export_failed_interrupted
        FailureClass.TIME_LIMIT -> R.string.export_failed_time_limit
        FailureClass.GRAPHICS -> R.string.export_failed_graphics
    }

fun Context.textOf(failure: ExportFailureReason): String = when (failure) {
    is ExportFailureReason.Classified -> getString(failure.failureClass.message)
    is ExportFailureReason.StorageShortage ->
        getString(R.string.export_failed_storage_shortage, Formatter.formatShortFileSize(this, failure.required.bytes))
    ExportFailureReason.Defect -> getString(R.string.export_failed_defect)
}

@get:StringRes
internal val ExportProgress.cardLabel: Int?
    get() = label.takeUnless { stage == ExportStage.SAVING && !restarting }

enum class ExportNoticeState {
    SAVING,
    SAVED,
    NOT_SAVED,
}

@StringRes
fun SaveKind.title(state: ExportNoticeState): Int = when (this) {
    is SaveKind.Rendered -> kind.title(state)
    SaveKind.Frame -> when (state) {
        ExportNoticeState.SAVING -> R.string.export_title_saving_frame
        ExportNoticeState.SAVED -> R.string.export_title_saved_frame
        ExportNoticeState.NOT_SAVED -> R.string.export_title_not_saved_frame
    }
}

@StringRes
internal fun RenderedKind.title(state: ExportNoticeState): Int = when (this) {
    RenderedKind.VIDEO -> when (state) {
        ExportNoticeState.SAVING -> R.string.export_title_saving_video
        ExportNoticeState.SAVED -> R.string.export_title_saved_video
        ExportNoticeState.NOT_SAVED -> R.string.export_title_not_saved_video
    }
    RenderedKind.AUDIO -> when (state) {
        ExportNoticeState.SAVING -> R.string.export_title_saving_audio
        ExportNoticeState.SAVED -> R.string.export_title_saved_audio
        ExportNoticeState.NOT_SAVED -> R.string.export_title_not_saved_audio
    }
}

@get:StringRes
internal val RenderedKind.stopMessage: Int
    get() = when (this) {
        RenderedKind.VIDEO -> R.string.video_export_stop_body
        RenderedKind.AUDIO -> R.string.video_export_stop_audio_body
    }

internal val EditorState.Export.noticeState: ExportNoticeState
    get() = when (this) {
        is EditorState.Exporting, is EditorState.Stopping -> ExportNoticeState.SAVING
        is EditorState.Failed -> ExportNoticeState.NOT_SAVED
    }
