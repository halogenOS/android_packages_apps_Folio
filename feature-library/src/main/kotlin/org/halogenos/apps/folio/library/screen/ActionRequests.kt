// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.library.screen

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.launch
import org.halogenos.apps.folio.core.library.ActionRequest
import org.halogenos.apps.folio.core.library.MediaAction
import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.library.R
import org.halogenos.apps.folio.store.actions.MediaActions
import org.halogenos.apps.folio.store.actions.RequestOutcome
import org.halogenos.apps.folio.ui.actions.MediaCommand
import org.halogenos.apps.folio.ui.actions.label
import org.halogenos.apps.folio.ui.R as UiR

@Stable
class ActionRequests internal constructor(
    private val start: (ActionRequest) -> Unit,
    private val share: (List<MediaFile>) -> Unit,
) {
    private var confirming by mutableStateOf<ActionRequest?>(null)

    fun run(request: ActionRequest) = start(request)

    fun perform(command: MediaCommand) = when (command) {
        is MediaCommand.Share -> share(command.files)
        is MediaCommand.Act -> ask(command.request)
    }

    fun ask(request: ActionRequest) {
        if (request.action.asksBeforeRunning) confirming = request else start(request)
    }

    @Composable
    fun Confirmation() {
        confirming?.let { request ->
            ActionConfirmation(
                request.action,
                onConfirm = {
                    start(request)
                    confirming = null
                },
                onDismiss = { confirming = null },
            )
        }
    }
}

@Composable
fun rememberActionRequests(actions: MediaActions, snackbar: SnackbarHostState): ActionRequests {
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    val context = LocalContext.current
    return remember(actions, snackbar, scope, resources, context) {
        ActionRequests(
            start = { request ->
                when (actions.request(request)) {
                    RequestOutcome.STARTED -> Unit
                    RequestOutcome.BUSY ->
                        scope.launch { snackbar.showSnackbar(resources.getString(R.string.action_busy)) }
                }
            },
            share = { files -> context.startActivity(shareIntent(context.contentResolver, files)) },
        )
    }
}

@Composable
private fun ActionConfirmation(action: MediaAction, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(action.label)) },
        text = { Text(stringResource(R.string.confirm_body)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(action.label)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.cancel)) } },
    )
}
