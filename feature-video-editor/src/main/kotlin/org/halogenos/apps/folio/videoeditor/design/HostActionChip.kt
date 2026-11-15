// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.launch
import org.halogenos.apps.folio.videoeditor.tools.Availability
import org.halogenos.apps.folio.videoeditor.tools.HostAction
import org.halogenos.apps.folio.videoeditor.tools.ToolHost
import org.halogenos.apps.folio.videoeditor.tools.text

@Composable
internal fun HostActionChip(action: HostAction, host: ToolHost, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val reason = (action.availability as? Availability.Blocked)?.text()
    EditorChip(
        label = stringResource(action.label),
        onClick = { scope.launch { action.run(host) } },
        modifier = modifier,
        enabled = reason == null,
        icon = action.icon,
        disabledReason = reason,
    )
}
