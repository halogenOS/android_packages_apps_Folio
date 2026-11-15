// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor

import androidx.annotation.StringRes
import org.halogenos.apps.folio.photoeditor.draft.DraftState
import org.halogenos.apps.folio.store.drafts.ClipboardState

enum class EditNotice(@param:StringRes val message: Int) {
    CLIPBOARD_UNREADABLE(R.string.editor_clipboard_unreadable),
    COPY_FAILED(R.string.editor_copy_failed),
    DRAFT_UNREADABLE(R.string.editor_draft_unreadable),
    DRAFT_NOT_KEPT(R.string.editor_draft_failed),
}

internal val ClipboardState.notice: EditNotice?
    get() = when (this) {
        ClipboardState.Empty, is ClipboardState.Holding -> null
        is ClipboardState.Unreadable -> EditNotice.CLIPBOARD_UNREADABLE
        is ClipboardState.CopyFailed -> EditNotice.COPY_FAILED
    }

internal val DraftState.notice: EditNotice?
    get() = when (this) {
        DraftState.Keeping -> null
        is DraftState.NotKept -> EditNotice.DRAFT_NOT_KEPT
        is DraftState.Unreadable -> EditNotice.DRAFT_UNREADABLE
    }
