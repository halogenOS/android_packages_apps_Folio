// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.speed

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.halogenos.apps.folio.edit.video.Rate
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.timeline.currentLocale
import org.halogenos.apps.folio.videoeditor.tools.PartLabel
import org.halogenos.apps.folio.videoeditor.tools.SaveNote
import org.halogenos.apps.folio.videoeditor.tools.ToolBlocker

internal enum class SpeedBlocker(@param:StringRes private val text: Int) : ToolBlocker {
    NEEDS_PART(R.string.video_editor_speed_needs_part),
    ;

    @Composable
    override fun text() = stringResource(text)
}

internal enum class SpeedSaveNote(@param:StringRes private val text: Int) : SaveNote {
    PREVIEW_UNAVAILABLE(R.string.video_editor_speed_preview_unavailable),
    ;

    @Composable
    override fun text() = stringResource(text)
}

internal data class SpeedPartLabel(val rate: Rate) : PartLabel {
    @Composable
    override fun text() = rate.label()
}

@Composable
internal fun Rate.label(): String = stringResource(R.string.video_editor_speed_factor, factorText(currentLocale()))
