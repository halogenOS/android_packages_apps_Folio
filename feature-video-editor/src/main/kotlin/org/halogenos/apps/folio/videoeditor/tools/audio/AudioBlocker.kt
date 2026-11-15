// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.audio

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.halogenos.apps.folio.edit.video.UnsupportedContent
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.save.text
import org.halogenos.apps.folio.videoeditor.tools.ToolBlocker

internal enum class AudioBlocker(@param:StringRes private val text: Int) : ToolBlocker {
    NO_RESULT(R.string.video_audio_no_result),
    ;

    @Composable
    override fun text() = stringResource(text)
}

internal data class UnsupportedSourceBlocker(val content: UnsupportedContent) : ToolBlocker {
    @Composable
    override fun text() = content.text()
}
