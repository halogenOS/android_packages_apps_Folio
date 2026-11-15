// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.transport

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.halogenos.apps.folio.core.video.FrameStep
import org.halogenos.apps.folio.engine.preview.TransportPlayback
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.ui.AppIconImage
import org.halogenos.apps.folio.ui.controls.FrameStepButton
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.design.EditorColors
import org.halogenos.apps.folio.videoeditor.design.EditorShapes
import org.halogenos.apps.folio.videoeditor.design.dimmed

internal val TransportControlSize = 48.dp

@Composable
internal fun TransportStepButton(step: FrameStep, transport: TransportPlayback, enabled: Boolean, holding: FrameStep?) {
    FrameStepButton(step, transport, enabled, holding == step, TransportControlSize, EditorColors.content)
}

@Composable
internal fun TransportPlayButton(transport: TransportPlayback, playing: Boolean, enabled: Boolean) {
    val label = stringResource(if (playing) R.string.video_editor_pause else R.string.video_editor_play)
    Box(
        Modifier.size(TransportControlSize)
            .dimmed(enabled)
            .background(EditorColors.content, EditorShapes.Control)
            .clickable(enabled = enabled, role = Role.Button) { if (playing) transport.pause() else transport.play() }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        AppIconImage(if (playing) AppIcon.PAUSE else AppIcon.PLAY, tint = EditorColors.stage)
    }
}
