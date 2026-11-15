// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.markup

import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.markup.AnnotationId
import org.halogenos.apps.folio.edit.markup.MarkupPoint

internal data class MarkupSelection(val scope: EditScope, val id: AnnotationId)

internal sealed interface MarkupDialog {
    data object CustomColor : MarkupDialog

    data class Text(val scope: EditScope, val anchor: MarkupPoint) : MarkupDialog
}
