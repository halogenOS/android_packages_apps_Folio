// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.workspace

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.halogenos.apps.folio.edit.draft.DraftRead
import org.halogenos.apps.folio.edit.video.UnsupportedContent
import org.halogenos.apps.folio.store.drafts.StoredRead
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.design.EditorColors
import org.halogenos.apps.folio.videoeditor.design.EditorSpacing
import org.halogenos.apps.folio.videoeditor.design.EditorType
import org.halogenos.apps.folio.videoeditor.save.text

private val BannerPaddingVertical = 10.dp

internal enum class RestoreProblem(@param:StringRes val message: Int) {
    STARTED_FROM_THE_ORIGINAL(R.string.video_editor_banner_restore_failed),
    SOME_ENTRIES_DROPPED(R.string.video_editor_banner_restore_partial),
    ;

    companion object {
        fun of(read: StoredRead<DraftRead>): RestoreProblem? = when (read) {
            StoredRead.Missing -> null
            is StoredRead.Unreadable -> STARTED_FROM_THE_ORIGINAL
            is StoredRead.Read -> when (val draft = read.value) {
                is DraftRead.Rejected -> STARTED_FROM_THE_ORIGINAL
                is DraftRead.Restored -> SOME_ENTRIES_DROPPED.takeIf { draft.dropped.isNotEmpty() }
            }
        }
    }
}

internal sealed interface EditorBanner {
    data class OtherSaveRunning(val percent: Int) : EditorBanner

    data class Unsupported(val content: UnsupportedContent) : EditorBanner

    data object DraftWriteFailed : EditorBanner

    data class Restore(val problem: RestoreProblem) : EditorBanner

    companion object {
        fun of(
            otherSavePercent: Int?,
            saveBlocker: UnsupportedContent?,
            draftWriteFailed: Boolean,
            restore: RestoreProblem?,
        ): EditorBanner? = otherSavePercent?.let(::OtherSaveRunning)
            ?: saveBlocker?.let(::Unsupported)
            ?: DraftWriteFailed.takeIf { draftWriteFailed }
            ?: restore?.let(::Restore)
    }
}

@Composable
private fun EditorBanner.text(): String = when (this) {
    is EditorBanner.OtherSaveRunning -> stringResource(R.string.video_save_another_running, percent)
    is EditorBanner.Unsupported -> content.text()
    EditorBanner.DraftWriteFailed -> stringResource(R.string.video_editor_banner_draft_write_failed)
    is EditorBanner.Restore -> stringResource(problem.message)
}

@Composable
internal fun EditorBannerRow(banner: EditorBanner, modifier: Modifier = Modifier) {
    Surface(
        modifier.semantics { liveRegion = LiveRegionMode.Polite },
        color = EditorColors.raised,
        contentColor = EditorColors.content,
    ) {
        Text(
            banner.text(),
            Modifier.padding(horizontal = EditorSpacing.Margin, vertical = BannerPaddingVertical),
            style = EditorType.Body,
        )
    }
}
