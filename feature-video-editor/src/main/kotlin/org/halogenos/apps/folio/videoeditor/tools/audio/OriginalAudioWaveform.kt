// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.audio

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.media.audio.analysis.AudioAnalysisState
import org.halogenos.apps.folio.media.audio.analysis.WaveformAnalysis
import org.halogenos.apps.folio.media.audio.source.DecodedAudioOutput

internal class OriginalAudioWaveform(
    private val analysis: WaveformAnalysis,
    private val decodeOriginal: suspend (DecodedAudioOutput) -> Unit,
) {
    private val analyzed = MutableStateFlow<AudioAnalysisState>(AudioAnalysisState.Loading)

    val state: StateFlow<AudioAnalysisState> = analyzed.asStateFlow()

    suspend fun analyze(facts: SourceFacts): AudioAnalysisState =
        analysis.analyze(facts.identity, facts.duration, decode = decodeOriginal).also { analyzed.value = it }
}
