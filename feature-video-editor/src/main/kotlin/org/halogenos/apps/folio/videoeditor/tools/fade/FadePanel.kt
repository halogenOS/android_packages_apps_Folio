// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.fade

import androidx.annotation.StringRes
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import kotlinx.coroutines.flow.MutableStateFlow
import org.halogenos.apps.folio.edit.tools.fade.FadeEnd
import org.halogenos.apps.folio.edit.tools.fade.FadeModule
import org.halogenos.apps.folio.edit.tools.fade.FadeState
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.dial.DialChip
import org.halogenos.apps.folio.videoeditor.dial.DialRuler
import org.halogenos.apps.folio.videoeditor.dial.durationDial
import org.halogenos.apps.folio.videoeditor.tools.TemporaryPanel
import org.halogenos.apps.folio.videoeditor.tools.collectPreviewOperable

@get:StringRes
private val FadeEnd.label: Int
    get() = when (this) {
        FadeEnd.IN -> R.string.video_fade_in
        FadeEnd.OUT -> R.string.video_fade_out
    }

private val FadeEnd.icon: AppIcon
    get() = when (this) {
        FadeEnd.IN -> AppIcon.FADE_IN
        FadeEnd.OUT -> AppIcon.FADE_OUT
    }

private val fadeDials = FadeEnd.entries.associateWith { end ->
    durationDial(
        id = end,
        label = end.label,
        icon = end.icon,
        module = FadeModule,
        longest = FadeState.LONGEST,
        scoped = false,
        read = { it[end] },
        write = { state, length -> state.with(end, length) },
    )
}

internal fun fadePanel(): TemporaryPanel {
    val chosen = MutableStateFlow(FadeEnd.IN)
    return TemporaryPanel(
        choices = { host ->
            val end by chosen.collectAsState()
            val operable = host.collectPreviewOperable()
            fadeDials.values.forEach { dial -> DialChip(host, dial, end, enabled = operable) { chosen.value = it } }
        },
        controls = { host ->
            val end by chosen.collectAsState()
            DialRuler(host, fadeDials.getValue(end), host.collectPreviewOperable())
        },
    )
}
