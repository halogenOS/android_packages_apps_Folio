// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.silence

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import kotlinx.coroutines.flow.MutableStateFlow
import org.halogenos.apps.folio.edit.tools.silence.SilenceSettings
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.media.audio.analysis.AudioAnalysisState
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.tools.AudioEditToolBlocker
import org.halogenos.apps.folio.videoeditor.tools.Availability
import org.halogenos.apps.folio.videoeditor.tools.HostAction
import org.halogenos.apps.folio.videoeditor.tools.ToolContext
import org.halogenos.apps.folio.videoeditor.tools.ToolContributions
import org.halogenos.apps.folio.videoeditor.tools.ToolHost
import org.halogenos.apps.folio.videoeditor.tools.ToolKey
import org.halogenos.apps.folio.videoeditor.tools.VideoTool
import org.halogenos.apps.folio.videoeditor.tools.cut.CutToolKey

internal object SilenceToolKey : ToolKey

internal class SilenceTool(
    private val analyzeSourceAudio: suspend (SourceFacts) -> AudioAnalysisState,
) : VideoTool {
    private val open = MutableStateFlow(false)
    private val settings = MutableStateFlow(SilenceSettings())

    override val key = SilenceToolKey

    override fun availability(context: ToolContext): Availability {
        val blocker = context.facts.audioEditBlocker()
        return when {
            context.saveBusy -> Availability.Restricted
            blocker != null -> Availability.Unavailable(AudioEditToolBlocker(blocker))
            else -> Availability.Available
        }
    }

    override fun contributions(context: ToolContext) = ToolContributions(
        tabActions = mapOf(
            CutToolKey to listOf(
                HostAction(R.string.video_silence_action, availability = availability(context)) { open.value = true },
            ),
        ),
    )

    @Composable
    override fun Dialog(host: ToolHost) {
        val shown by open.collectAsState()
        val chosen by settings.collectAsState()
        if (shown) {
            SilenceDialog(
                host,
                analyzeSourceAudio,
                chosen,
                onSettings = { settings.value = it },
                onClose = { open.value = false },
            )
        }
    }
}
