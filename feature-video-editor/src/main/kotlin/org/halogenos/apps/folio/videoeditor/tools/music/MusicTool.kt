// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.music

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.plan.AudioGraphSpec
import org.halogenos.apps.folio.edit.tools.music.AddedAudio
import org.halogenos.apps.folio.edit.tools.music.MusicModule
import org.halogenos.apps.folio.edit.tools.music.MusicState
import org.halogenos.apps.folio.edit.video.InputRef
import org.halogenos.apps.folio.media.audio.analysis.AudioAnalysisState
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.ui.R as UiR
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.design.ChipStrip
import org.halogenos.apps.folio.videoeditor.design.ControlBehavior
import org.halogenos.apps.folio.videoeditor.design.DialogAction
import org.halogenos.apps.folio.videoeditor.design.DialogEmphasis
import org.halogenos.apps.folio.videoeditor.design.EditorChip
import org.halogenos.apps.folio.videoeditor.design.EditorColors
import org.halogenos.apps.folio.videoeditor.design.EditorDialog
import org.halogenos.apps.folio.videoeditor.design.EditorType
import org.halogenos.apps.folio.videoeditor.design.StripDivider
import org.halogenos.apps.folio.videoeditor.dial.Dial
import org.halogenos.apps.folio.videoeditor.dial.DialChip
import org.halogenos.apps.folio.videoeditor.dial.DialRuler
import org.halogenos.apps.folio.videoeditor.tools.Availability
import org.halogenos.apps.folio.videoeditor.tools.ExternalInputTool
import org.halogenos.apps.folio.videoeditor.tools.LaneProvider
import org.halogenos.apps.folio.videoeditor.tools.ToolContext
import org.halogenos.apps.folio.videoeditor.tools.ToolContributions
import org.halogenos.apps.folio.videoeditor.tools.ToolHost
import org.halogenos.apps.folio.videoeditor.tools.ToolKey
import org.halogenos.apps.folio.videoeditor.tools.TrackChoice
import org.halogenos.apps.folio.videoeditor.tools.VideoTool
import org.halogenos.apps.folio.videoeditor.tools.audio.AudioDial
import org.halogenos.apps.folio.videoeditor.tools.collectWholeState
import org.halogenos.apps.folio.videoeditor.tools.updateWhole

private val AUDIO_DOCUMENTS = arrayOf("audio/*")

internal object MusicToolKey : ToolKey

private sealed interface MusicChip {
    data object Add : MusicChip

    data object ReplaceOriginal : MusicChip

    data class Level(val dial: Dial<AudioDial, *>) : MusicChip

    data object Divider : MusicChip

    data object Loop : MusicChip

    data object Replace : MusicChip

    data object Remove : MusicChip
}

internal class MusicTool(
    private val input: MusicInputController,
    private val originalAnalysis: StateFlow<AudioAnalysisState>,
    private val shownIn: ToolKey,
) : VideoTool, ExternalInputTool {
    override val key = MusicToolKey
    override val modules = listOf(MusicModule)
    private val pickRefusal = MutableStateFlow<AddedAudioIssue?>(null)

    override fun contributionFlow(context: ToolContext): Flow<ToolContributions> =
        input.statuses.map { statuses -> contributions(context, statuses) }

    fun contributions(context: ToolContext, statuses: Map<ContentUri, AddedInputStatus>): ToolContributions {
        val added = context.document.modules.effective(MusicModule, EditScope.Whole).added
        val status = added?.let { statuses[it.input.uri] ?: AddedInputStatus.UNCHECKED }
        val track = TrackChoice(
            if (added == null) R.string.video_music_add else R.string.video_music_added,
            pinnedRow = { host -> AddedTrackRow(host) },
            panel = { host -> AddedTrackPanel(host) },
        )
        return ToolContributions(
            saveBlockers = listOfNotNull(status?.saveBlocker),
            lanes = added?.let { mapOf(shownIn to lane(it, context.plan.audio)) }.orEmpty(),
            trackChoices = mapOf(shownIn to listOf(track)),
        )
    }

    private fun lane(added: AddedAudio, graph: AudioGraphSpec?): LaneProvider = { axis, host ->
        val statuses by input.statuses.collectAsState()
        val analysis by originalAnalysis.collectAsState()
        AddedAudioLane(axis, added, graph, statuses[added.input.uri] ?: AddedInputStatus.UNCHECKED, analysis, host)
    }

    override fun observeInputs(scope: CoroutineScope, inputs: Flow<List<InputRef>>) =
        input.observeInputs(scope, inputs)

    override fun releaseInputsExcept(uris: Set<ContentUri>) = input.releaseInputsExcept(uris)

    @Composable
    private fun AddedTrackRow(host: ToolHost) {
        val statuses by input.statuses.collectAsState()
        val refusal by pickRefusal.collectAsState()
        val added = host.collectWholeState(MusicModule).added
        val reason = refusal?.reason ?: added?.let { (statuses[it.input.uri] ?: AddedInputStatus.UNCHECKED).reason }
        val text = reason?.let { stringResource(it) } ?: added?.input?.name ?: return
        Text(
            text,
            style = EditorType.Body,
            color = if (refusal != null) EditorColors.destructive else EditorColors.contentVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }

    @Composable
    private fun AddedTrackPanel(host: ToolHost) {
        val state = host.collectWholeState(MusicModule)
        val added = state.added
        val coroutines = rememberCoroutineScope()
        var replacesOriginal by rememberSaveable { mutableStateOf(false) }
        var confirmingReplace by rememberSaveable { mutableStateOf(false) }
        var selected by rememberSaveable { mutableStateOf(AudioDial.VOLUME) }
        val dials = remember { addedAudioDials() }
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                coroutines.launch {
                    when (val acceptance = input.accept(uri, replacesOriginal)) {
                        is InputAcceptance.Accepted -> host.set(MusicModule, EditScope.Whole, acceptance.state)
                        is InputAcceptance.Refused -> pickRefusal.value = acceptance.issue
                    }
                }
            }
        }
        fun pick(replacing: Boolean) {
            replacesOriginal = replacing
            pickRefusal.value = null
            if (added != null) confirmingReplace = true else picker.launch(AUDIO_DOCUMENTS)
        }
        if (confirmingReplace) {
            EditorDialog(
                title = stringResource(R.string.video_music_replace_title),
                onDismissRequest = { confirmingReplace = false },
                actions = listOf(
                    DialogAction(stringResource(UiR.string.cancel), { confirmingReplace = false }),
                    DialogAction(
                        stringResource(R.string.video_music_replace),
                        {
                            confirmingReplace = false
                            picker.launch(AUDIO_DOCUMENTS)
                        },
                        emphasis = DialogEmphasis.PRIMARY,
                    ),
                ),
            )
        }
        val chips = remember(dials, added == null) {
            if (added == null) {
                listOf(MusicChip.Add, MusicChip.ReplaceOriginal)
            } else {
                dials.map(MusicChip::Level) +
                    listOf(MusicChip.Divider, MusicChip.Loop, MusicChip.Replace, MusicChip.Remove)
            }
        }
        val chosen = chips.firstOrNull { it is MusicChip.Level && it.dial.id == selected }
        ChipStrip(chips, selected = chosen) { chip ->
            when (chip) {
                MusicChip.Add -> EditorChip(
                    stringResource(R.string.video_music_add),
                    { pick(replacing = false) },
                    icon = AppIcon.AUDIO,
                )
                MusicChip.ReplaceOriginal -> EditorChip(
                    stringResource(R.string.video_music_replace_original),
                    { pick(replacing = true) },
                    icon = AppIcon.AUDIO,
                )
                is MusicChip.Level -> DialChip(host, chip.dial, selected) { selected = it }
                MusicChip.Divider -> StripDivider()
                MusicChip.Loop -> EditorChip(
                    stringResource(R.string.video_music_loop),
                    { host.updateWhole(MusicModule) { it.copy(added = it.added?.run { copy(loop = !loop) }) } },
                    behavior = ControlBehavior.Toggle(added?.loop == true),
                )
                MusicChip.Replace -> EditorChip(
                    stringResource(R.string.video_music_replace),
                    { pick(replacing = false) },
                    icon = AppIcon.AUDIO,
                )
                MusicChip.Remove -> EditorChip(
                    stringResource(R.string.video_music_remove),
                    { host.set(MusicModule, EditScope.Whole, MusicState()) },
                    icon = AppIcon.TRASH,
                )
            }
        }
        if (added != null) DialRuler(host, dials.first { it.id == selected }, enabled = true)
    }
}

private val AddedInputStatus.reason: Int?
    get() = when (this) {
        is AddedInputStatus.Refused -> issue.reason
        is AddedInputStatus.Validating -> R.string.video_music_grant_restart.takeIf { sessionOnly }
        is AddedInputStatus.Ready -> R.string.video_music_grant_restart.takeIf { sessionOnly }
            ?: R.string.video_audio_waveform_failed.takeIf { analysis is AudioAnalysisState.Failed }
    }

private val AddedInputStatus.saveBlocker: Availability.Unavailable?
    get() = when (this) {
        is AddedInputStatus.Refused -> Availability.Unavailable(issue)
        is AddedInputStatus.Validating -> Availability.Unavailable(AddedAudioIssue.UNAVAILABLE)
        is AddedInputStatus.Ready -> null
    }
