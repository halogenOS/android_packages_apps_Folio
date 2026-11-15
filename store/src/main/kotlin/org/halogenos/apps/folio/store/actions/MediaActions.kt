// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.actions

import android.content.ContentResolver
import android.content.IntentSender
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch
import org.halogenos.apps.folio.core.library.ActionNotice
import org.halogenos.apps.folio.core.library.ActionOutcome
import org.halogenos.apps.folio.core.library.ActionProgress
import org.halogenos.apps.folio.core.library.ActionRequest
import org.halogenos.apps.folio.core.library.ActionStep
import org.halogenos.apps.folio.core.library.MediaAction
import org.halogenos.apps.folio.core.library.MediaLibrary
import org.halogenos.apps.folio.core.media.MediaKey
import org.halogenos.apps.folio.store.library.contentUri

private const val CONSENT_URIS_PER_REQUEST = 2_000

enum class RequestOutcome {
    STARTED,
    BUSY,
}

enum class ConsentResult(val outcome: ActionOutcome?) {
    GRANTED(outcome = null),
    REFUSED(ActionOutcome.CANCELLED),
    FAILED(ActionOutcome.FAILED),
}

class MediaActions(
    private val resolver: ContentResolver,
    private val library: MediaLibrary,
    private val scope: CoroutineScope,
    restored: ActionProgress?,
) {
    private val mutableProgress = MutableStateFlow(restored)
    private val consents = Channel<IntentSender>(Channel.UNLIMITED)
    private val endings = Channel<ActionNotice>(Channel.UNLIMITED)
    val progress: StateFlow<ActionProgress?> = mutableProgress.asStateFlow()
    val consentRequests: Flow<IntentSender> = consents.receiveAsFlow()
    val notices: SharedFlow<ActionNotice> = endings.receiveAsFlow().shareIn(scope, SharingStarted.WhileSubscribed())

    fun request(request: ActionRequest): RequestOutcome =
        if (progress.value == null) {
            ask(ActionProgress.start(request, CONSENT_URIS_PER_REQUEST))
            RequestOutcome.STARTED
        } else {
            RequestOutcome.BUSY
        }

    fun onConsent(result: ConsentResult) {
        val current = checkNotNull(progress.value) { "A consent result arrived while no action was waiting for one" }
        val step = result.outcome?.let { ActionStep.Ended(current.end(it)) } ?: current.confirm()
        when (step) {
            is ActionStep.Next -> ask(step.progress)
            is ActionStep.Ended -> scope.launch {
                library.reread(step.notice.changed)
                mutableProgress.value = null
                endings.send(step.notice)
            }
        }
    }

    private fun ask(progress: ActionProgress) {
        mutableProgress.value = progress
        consents.trySend(consentFor(progress.action, progress.pending.map(MediaKey::contentUri))).getOrThrow()
    }

    private fun consentFor(action: MediaAction, uris: List<Uri>): IntentSender = when (action) {
        MediaAction.FAVORITE -> MediaStore.createFavoriteRequest(resolver, uris, true)
        MediaAction.UNFAVORITE -> MediaStore.createFavoriteRequest(resolver, uris, false)
        MediaAction.TRASH -> MediaStore.createTrashRequest(resolver, uris, true)
        MediaAction.RESTORE -> MediaStore.createTrashRequest(resolver, uris, false)
        MediaAction.DELETE -> MediaStore.createDeleteRequest(resolver, uris)
    }.intentSender
}
