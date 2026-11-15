// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.dial

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import kotlin.time.Duration.Companion.milliseconds
import org.halogenos.apps.folio.core.controls.RulerScale
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.edit.document.EditModule
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.ModuleState
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.plan.Gain
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.ui.controls.ruler.AdjustmentRuler
import org.halogenos.apps.folio.ui.controls.ruler.rememberRulerNumber
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.design.ControlBehavior
import org.halogenos.apps.folio.videoeditor.design.EditorChip
import org.halogenos.apps.folio.videoeditor.design.EditorIconButton
import org.halogenos.apps.folio.videoeditor.design.EditorSpacing
import org.halogenos.apps.folio.videoeditor.design.ScopeControlSlot
import org.halogenos.apps.folio.videoeditor.extensions.org.halogenos.apps.folio.core.controls.fromRulerValue
import org.halogenos.apps.folio.videoeditor.extensions.org.halogenos.apps.folio.core.controls.rulerValue
import org.halogenos.apps.folio.videoeditor.extensions.org.halogenos.apps.folio.core.controls.secondsOver
import org.halogenos.apps.folio.videoeditor.tools.ToolHost

private val DurationStep = 100.milliseconds

internal class Dial<out K : Any, S : ModuleState>(
    val id: K,
    @param:StringRes val label: Int,
    val icon: AppIcon,
    val scale: RulerScale,
    val neutral: Int,
    val scoped: Boolean,
    private val module: EditModule<S>,
    private val read: (S) -> Int,
    private val write: (S, Int) -> S,
) {
    private fun scopeOf(current: EditScope): EditScope = if (scoped) current else EditScope.Whole

    fun valueIn(document: VideoDocument, scope: EditScope): Int =
        read(document.modules.effective(module, scopeOf(scope)))

    fun edited(document: VideoDocument, scope: EditScope, value: Int): VideoDocument {
        val target = scopeOf(scope)
        return document.with(module, target, write(document.modules.effective(module, target), value))
    }
}

internal fun <K : Any, S : ModuleState> gainDial(
    id: K,
    @StringRes label: Int,
    icon: AppIcon,
    module: EditModule<S>,
    loudest: Gain,
    neutral: Gain,
    scoped: Boolean,
    read: (S) -> Gain,
    write: (S, Gain) -> S,
) = Dial(
    id = id,
    label = label,
    icon = icon,
    scale = RulerScale(0..loudest.perMille, step = Gain.ONE_PERCENT.perMille, unit = Gain.ONE_PERCENT.perMille),
    neutral = neutral.perMille,
    scoped = scoped,
    module = module,
    read = { read(it).perMille },
    write = { state, perMille -> write(state, Gain(perMille)) },
)

internal fun <K : Any, S : ModuleState> durationDial(
    id: K,
    @StringRes label: Int,
    icon: AppIcon,
    module: EditModule<S>,
    longest: MediaDuration,
    scoped: Boolean,
    read: (S) -> MediaDuration,
    write: (S, MediaDuration) -> S,
) = Dial(
    id = id,
    label = label,
    icon = icon,
    scale = RulerScale.secondsOver(MediaDuration.ZERO..longest, DurationStep),
    neutral = MediaDuration.ZERO.rulerValue,
    scoped = scoped,
    module = module,
    read = { read(it).rulerValue },
    write = { state, value -> write(state, MediaDuration.fromRulerValue(value)) },
)

@Composable
internal fun DialRuler(host: ToolHost, dial: Dial<*, *>, enabled: Boolean) {
    val document by host.document.collectAsState()
    val scope by host.scope.collectAsState()
    val value = dial.valueIn(document, scope)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = EditorSpacing.Margin),
        horizontalArrangement = Arrangement.spacedBy(EditorSpacing.Gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dial.scoped) ScopeControlSlot()
        AdjustmentRuler(
            key = dial.id,
            value = value,
            scale = dial.scale,
            label = stringResource(dial.label),
            enabled = enabled,
            onValueChange = { next -> host.edit { dial.edited(it, scope, next) } },
            onGestureStart = host::gesture,
            modifier = Modifier.weight(1f),
        )
        EditorIconButton(AppIcon.RESTORE, R.string.video_dial_reset, enabled && value != dial.neutral, {
            host.edit { dial.edited(it, scope, dial.neutral) }
        })
    }
}

@Composable
internal fun <K : Any> DialChip(
    host: ToolHost,
    dial: Dial<K, *>,
    selected: K,
    enabled: Boolean = true,
    onSelect: (K) -> Unit,
) {
    val document by host.document.collectAsState()
    val scope by host.scope.collectAsState()
    val value = dial.valueIn(document, scope)
    val number = rememberRulerNumber(dial.scale, value)
    EditorChip(
        stringResource(dial.label),
        { onSelect(dial.id) },
        behavior = ControlBehavior.Choice(dial.id == selected),
        enabled = enabled,
        icon = dial.icon,
        value = number.takeIf { value != dial.neutral },
    )
}
