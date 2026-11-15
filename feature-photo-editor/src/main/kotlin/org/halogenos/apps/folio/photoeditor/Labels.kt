// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor

import androidx.annotation.StringRes
import org.halogenos.apps.folio.edit.markup.MarkupShape
import org.halogenos.apps.folio.ui.edit.MarkupAction

@get:StringRes
internal val MarkupAction.label: Int
    get() = when (this) {
        is MarkupAction.Draw -> shape.label
        MarkupAction.Erase -> R.string.editor_eraser
        MarkupAction.Select -> R.string.editor_select
    }

@get:StringRes
private val MarkupShape.label: Int
    get() = when (this) {
        MarkupShape.PEN -> R.string.editor_pen
        MarkupShape.PENCIL -> R.string.editor_pencil
        MarkupShape.HIGHLIGHTER -> R.string.editor_highlighter
        MarkupShape.LINE -> R.string.editor_line
        MarkupShape.ARROW -> R.string.editor_arrow
        MarkupShape.RECTANGLE -> R.string.editor_rectangle
        MarkupShape.ELLIPSE -> R.string.editor_ellipse
        MarkupShape.TEXT -> R.string.editor_text
        MarkupShape.REDACT -> R.string.editor_redact
    }
