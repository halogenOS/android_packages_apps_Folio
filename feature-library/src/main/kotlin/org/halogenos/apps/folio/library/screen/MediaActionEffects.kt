// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.library.screen

import android.app.Activity
import android.content.res.Resources
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalResources
import kotlinx.coroutines.launch
import org.halogenos.apps.folio.core.library.ActionNotice
import org.halogenos.apps.folio.core.library.ActionOutcome
import org.halogenos.apps.folio.core.library.ActionRequest
import org.halogenos.apps.folio.core.library.MediaAction
import org.halogenos.apps.folio.library.R
import org.halogenos.apps.folio.ui.steps.label
import org.halogenos.apps.folio.store.actions.ConsentResult
import org.halogenos.apps.folio.store.actions.MediaActions

@Composable
fun MediaActionEffects(actions: MediaActions, snackbar: SnackbarHostState, onRequest: (ActionRequest) -> Unit) {
    val consent = rememberLauncherForActivityResult(StartIntentSenderForResult()) { actions.onConsent(it.consent) }
    LaunchedEffect(actions, consent) {
        actions.consentRequests.collect { consent.launch(IntentSenderRequest.Builder(it).build()) }
    }
    val resources = LocalResources.current
    LaunchedEffect(actions, resources) {
        actions.notices.collect { notice ->
            launch {
                val step = notice.nextStep
                val result = snackbar.showSnackbar(
                    resources.message(notice),
                    actionLabel = step?.let { resources.getString(it.label) },
                )
                if (result == SnackbarResult.ActionPerformed && step != null) onRequest(step.request)
            }
        }
    }
}

private val ActivityResult.consent: ConsentResult
    get() = when {
        resultCode == Activity.RESULT_OK -> ConsentResult.GRANTED
        data?.hasExtra(StartIntentSenderForResult.EXTRA_SEND_INTENT_EXCEPTION) == true -> ConsentResult.FAILED
        else -> ConsentResult.REFUSED
    }

private fun Resources.message(notice: ActionNotice): String = when {
    notice.outcome == ActionOutcome.FAILED ->
        getQuantityString(R.plurals.action_failed, notice.unchanged.size, notice.unchanged.size)
    notice.changed.isEmpty() -> getString(R.string.action_cancelled)
    else -> getQuantityString(notice.action.changedMessage, notice.changed.size, notice.changed.size)
}

private val MediaAction.changedMessage: Int
    get() = when (this) {
        MediaAction.FAVORITE -> R.plurals.action_favorited
        MediaAction.UNFAVORITE -> R.plurals.action_unfavorited
        MediaAction.TRASH -> R.plurals.action_trashed
        MediaAction.RESTORE -> R.plurals.action_restored
        MediaAction.DELETE -> R.plurals.action_deleted
    }
