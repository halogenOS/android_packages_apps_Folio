// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools

import kotlinx.coroutines.flow.StateFlow
import org.halogenos.apps.folio.store.drafts.ClipboardState

internal interface AdjustmentSharing {
    val clipboard: StateFlow<ClipboardState>

    suspend fun copy(host: ToolHost)

    suspend fun paste(host: ToolHost)
}
