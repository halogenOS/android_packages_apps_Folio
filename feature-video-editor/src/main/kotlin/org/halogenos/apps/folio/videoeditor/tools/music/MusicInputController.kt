// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.music

import android.content.Context
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.edit.tools.music.AddedAudio
import org.halogenos.apps.folio.edit.tools.music.MusicState
import org.halogenos.apps.folio.edit.video.InputRef
import org.halogenos.apps.folio.edit.video.SourceIdentity
import org.halogenos.apps.folio.engine.audio.decodeAddedAudio
import org.halogenos.apps.folio.logging.warn
import org.halogenos.apps.folio.media.audio.analysis.AudioAnalysisState
import org.halogenos.apps.folio.media.audio.analysis.WaveformAnalysis
import org.halogenos.apps.folio.media.audio.source.AudioInputException
import org.halogenos.apps.folio.media.audio.source.AudioInputFailure
import org.halogenos.apps.folio.media.audio.source.AudioInputReader
import org.halogenos.apps.folio.media.decode.CodecBudget
import org.halogenos.apps.folio.store.library.toUri
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.tools.ToolBlocker

internal enum class AddedAudioIssue(@param:StringRes val reason: Int) : ToolBlocker {
    FORMAT(R.string.video_music_format_refused),
    UNAVAILABLE(R.string.video_music_unavailable),
    CHANGED(R.string.video_music_changed),
    GRANT(R.string.video_music_grant_missing),
    ;

    @Composable
    override fun text() = stringResource(reason)
}

private val AudioInputFailure.issue: AddedAudioIssue
    get() = when (this) {
        AudioInputFailure.CHANGED -> AddedAudioIssue.CHANGED
        AudioInputFailure.GRANT -> AddedAudioIssue.GRANT
        AudioInputFailure.FORMAT -> AddedAudioIssue.FORMAT
        AudioInputFailure.UNAVAILABLE -> AddedAudioIssue.UNAVAILABLE
    }

internal sealed interface AddedInputStatus {
    val sessionOnly: Boolean

    data class Validating(override val sessionOnly: Boolean) : AddedInputStatus

    data class Ready(override val sessionOnly: Boolean, val analysis: AudioAnalysisState) : AddedInputStatus

    data class Refused(val issue: AddedAudioIssue) : AddedInputStatus {
        override val sessionOnly: Boolean get() = false
    }

    companion object {
        val UNCHECKED = Validating(sessionOnly = false)
    }
}

internal sealed interface InputAcceptance {
    data class Accepted(val state: MusicState) : InputAcceptance

    data class Refused(val issue: AddedAudioIssue) : InputAcceptance
}

internal interface MusicInputController {
    val statuses: StateFlow<Map<ContentUri, AddedInputStatus>>

    fun observeInputs(scope: CoroutineScope, inputs: Flow<List<InputRef>>)

    fun releaseInputsExcept(uris: Set<ContentUri>)

    suspend fun accept(uri: Uri, replacesOriginal: Boolean): InputAcceptance
}

internal class AndroidMusicInputController(
    context: Context,
    private val grants: AddedAudioGrants,
    private val inputs: AudioInputReader,
    private val waveforms: WaveformAnalysis,
    private val codecs: CodecBudget,
) : MusicInputController {
    private val context = context.applicationContext
    private val mutableStatuses = MutableStateFlow<Map<ContentUri, AddedInputStatus>>(emptyMap())

    override val statuses: StateFlow<Map<ContentUri, AddedInputStatus>> = mutableStatuses.asStateFlow()

    override fun observeInputs(scope: CoroutineScope, inputs: Flow<List<InputRef>>) {
        scope.launch {
            inputs
                .map { it.firstOrNull() }
                .distinctUntilChanged()
                .collectLatest { reference -> reference?.let { validate(it) } }
        }
    }

    override fun releaseInputsExcept(uris: Set<ContentUri>) =
        grants.releaseExcept(uris).forEach { warn("The read grant of an added audio file was not released", it.cause) }

    override suspend fun accept(uri: Uri, replacesOriginal: Boolean): InputAcceptance = try {
        val accepted = inputs.read(uri)
        val persisted = grants.take(accepted.input.uri)
        update(accepted.input.uri) { AddedInputStatus.Validating(sessionOnly = !persisted) }
        InputAcceptance.Accepted(
            MusicState(
                AddedAudio(
                    accepted.input,
                    length = accepted.duration,
                    trimEnd = accepted.duration,
                    replacesOriginal = replacesOriginal,
                ),
            ),
        )
    } catch (refusal: AudioInputException) {
        InputAcceptance.Refused(refusal.failure.issue)
    }

    private suspend fun validate(reference: InputRef) {
        update(reference.uri) { AddedInputStatus.Validating(sessionOnly = it.sessionOnly) }
        try {
            val accepted = inputs.read(reference.uri.toUri(), expected = reference)
            val analysis = waveforms.analyze(SourceIdentity.of(reference), accepted.duration) { output ->
                decodeAddedAudio(context, accepted, codecs, output)
            }
            update(reference.uri) { AddedInputStatus.Ready(sessionOnly = it.sessionOnly, analysis = analysis) }
        } catch (refusal: AudioInputException) {
            update(reference.uri) { AddedInputStatus.Refused(refusal.failure.issue) }
        }
    }

    private fun update(uri: ContentUri, change: (AddedInputStatus) -> AddedInputStatus) =
        mutableStatuses.update { it + (uri to change(it[uri] ?: AddedInputStatus.UNCHECKED)) }
}
