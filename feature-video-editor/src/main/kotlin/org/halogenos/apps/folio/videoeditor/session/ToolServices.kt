// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.session

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import org.halogenos.apps.folio.engine.preview.PreviewClocks
import org.halogenos.apps.folio.videoeditor.tools.AdjustmentSharing

internal class ToolServices(
    val sharing: AdjustmentSharing,
    val opened: StateFlow<OpenedVideo?>,
    val clocks: StateFlow<PreviewClocks?>,
    val dialogs: WorkspaceDialogs,
    val scope: CoroutineScope,
)
