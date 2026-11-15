// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.session

import kotlinx.coroutines.flow.StateFlow
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.store.drafts.AdjustmentClipboard
import org.halogenos.apps.folio.store.drafts.ClipboardState
import org.halogenos.apps.folio.videoeditor.extensions.org.halogenos.apps.folio.edit.document.photoAdjustments
import org.halogenos.apps.folio.videoeditor.extensions.org.halogenos.apps.folio.edit.document.withPhotoAdjustments
import org.halogenos.apps.folio.videoeditor.tools.AdjustmentSharing
import org.halogenos.apps.folio.videoeditor.tools.ToolHost

internal class SessionAdjustmentSharing(private val shared: AdjustmentClipboard) : AdjustmentSharing {
    override val clipboard: StateFlow<ClipboardState> get() = shared.state

    override suspend fun copy(host: ToolHost) = shared.copy(host.document.value.photoAdjustments(host.scope.value))

    override suspend fun paste(host: ToolHost) {
        shared.refresh()
        val adjustments = shared.state.value.pastable ?: return
        val scope = host.scope.value
        host.edit { current ->
            if (scope is EditScope.Part && !current.cuts.hasPart(scope.source)) current
            else current.withPhotoAdjustments(scope, adjustments)
        }
    }
}
