// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.markup

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.halogenos.apps.folio.edit.markup.MarkupShape
import org.halogenos.apps.folio.edit.tools.markup.MarkupAdditionLimit
import org.halogenos.apps.folio.edit.tools.markup.MarkupModule
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.ui.controls.ruler.AdjustmentRuler
import org.halogenos.apps.folio.ui.controls.ruler.rememberRulerNumber
import org.halogenos.apps.folio.ui.edit.MarkupAction
import org.halogenos.apps.folio.ui.edit.MarkupPen
import org.halogenos.apps.folio.ui.edit.StrokeProperty
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.design.ChipSize
import org.halogenos.apps.folio.videoeditor.design.ChipStrip
import org.halogenos.apps.folio.videoeditor.design.ColorChoiceSwatch
import org.halogenos.apps.folio.videoeditor.design.ControlBehavior
import org.halogenos.apps.folio.videoeditor.design.EditorChip
import org.halogenos.apps.folio.videoeditor.design.EditorColors
import org.halogenos.apps.folio.videoeditor.design.EditorIconButton
import org.halogenos.apps.folio.videoeditor.design.EditorSpacing
import org.halogenos.apps.folio.videoeditor.design.EditorType
import org.halogenos.apps.folio.videoeditor.design.LocalScopeControl
import org.halogenos.apps.folio.videoeditor.design.StripDivider
import org.halogenos.apps.folio.videoeditor.design.SwatchChoice
import org.halogenos.apps.folio.videoeditor.design.swatchChoiceOf
import org.halogenos.apps.folio.videoeditor.design.swatchChoices
import org.halogenos.apps.folio.videoeditor.tools.ToolHost
import org.halogenos.apps.folio.videoeditor.tools.collectPreviewOperable

@get:StringRes
private val MarkupShape.label: Int
    get() = when (this) {
        MarkupShape.PEN -> R.string.video_markup_pen
        MarkupShape.PENCIL -> R.string.video_markup_pencil
        MarkupShape.HIGHLIGHTER -> R.string.video_markup_highlighter
        MarkupShape.LINE -> R.string.video_markup_line
        MarkupShape.ARROW -> R.string.video_markup_arrow
        MarkupShape.RECTANGLE -> R.string.video_markup_rectangle
        MarkupShape.ELLIPSE -> R.string.video_markup_ellipse
        MarkupShape.TEXT -> R.string.video_markup_text
        MarkupShape.REDACT -> R.string.video_markup_redact
    }

@get:StringRes
private val MarkupAction.label: Int
    get() = when (this) {
        is MarkupAction.Draw -> shape.label
        MarkupAction.Erase -> R.string.video_markup_eraser
        MarkupAction.Select -> R.string.video_markup_select
    }

private sealed interface MarkupActionChip {
    data class Action(val action: MarkupAction) : MarkupActionChip

    data object Divider : MarkupActionChip
}

private val markupActionChips = MarkupAction.GROUPS.flatMapIndexed { index, group ->
    listOfNotNull(MarkupActionChip.Divider.takeIf { index > 0 }) + group.map(MarkupActionChip::Action)
}

private sealed interface MarkupStyleChip {
    data object ScopeControl : MarkupStyleChip

    data class Swatch(val choice: SwatchChoice) : MarkupStyleChip

    data class LimitReached(val limit: MarkupAdditionLimit) : MarkupStyleChip
}

@get:StringRes
internal val MarkupAdditionLimit.reason: Int
    get() = when (this) {
        MarkupAdditionLimit.SCOPE -> R.string.video_markup_limit_scope
        MarkupAdditionLimit.DOCUMENT -> R.string.video_markup_limit_document
    }

@Composable
private fun ToolHost.additionLimit(): MarkupAdditionLimit? {
    val shown by document.collectAsState()
    val current by scope.collectAsState()
    return MarkupModule.additionLimit(shown, current)
}

@Composable
internal fun MarkupActionStrip(host: ToolHost, state: MarkupToolState) {
    val pen by state.pen.collectAsState()
    val enabled = host.collectPreviewOperable()
    val limitReason = host.additionLimit()?.let { stringResource(it.reason) }
    ChipStrip(markupActionChips, selected = MarkupActionChip.Action(pen.action)) { chip ->
        when (chip) {
            is MarkupActionChip.Action -> {
                val action = chip.action
                val blocked = action is MarkupAction.Draw && limitReason != null
                EditorChip(
                    stringResource(action.label),
                    { state.choose(action) },
                    behavior = ControlBehavior.Choice(action == pen.action),
                    enabled = enabled && !blocked,
                    disabledReason = limitReason?.takeIf { blocked },
                )
            }
            MarkupActionChip.Divider -> StripDivider()
        }
    }
}

@Composable
internal fun MarkupStyleControls(host: ToolHost, state: MarkupToolState) {
    val pen by state.pen.collectAsState()
    val selection by state.selection.collectAsState()
    val document by host.document.collectAsState()
    val scope by host.scope.collectAsState()
    val enabled = host.collectPreviewOperable()
    val limit = MarkupModule.additionLimit(document, scope)
    val scopeControl = LocalScopeControl.current
    val deletable = selection?.takeIf { it.scope == scope }?.let { chosen ->
        document.modules.effective(MarkupModule, scope).annotations.any { it.id == chosen.id }
    } == true
    Row(Modifier.fillMaxWidth().heightIn(min = EditorSpacing.Target), verticalAlignment = Alignment.CenterVertically) {
        val chips = listOfNotNull(MarkupStyleChip.ScopeControl.takeIf { scopeControl != null }) +
            (limit?.let { listOf(MarkupStyleChip.LimitReached(it)) } ?: swatchChoices.map(MarkupStyleChip::Swatch))
        val selected = swatchChoiceOf(pen.color)?.let(MarkupStyleChip::Swatch)
        ChipStrip(chips, Modifier.weight(1f), selected = selected.takeIf { limit == null }) { chip ->
            when (chip) {
                MarkupStyleChip.ScopeControl -> scopeControl?.invoke()
                is MarkupStyleChip.Swatch -> ColorChoiceSwatch(
                    chip.choice,
                    pen.color,
                    enabled,
                    { color -> state.changePen { it.copy(color = color) } },
                    { state.open(MarkupDialog.CustomColor) },
                )
                is MarkupStyleChip.LimitReached -> Text(
                    stringResource(chip.limit.reason),
                    style = EditorType.Body,
                    color = EditorColors.contentVariant,
                    maxLines = 1,
                )
            }
        }
        if (deletable) {
            EditorIconButton(
                AppIcon.TRASH,
                R.string.video_markup_delete,
                enabled,
                { state.deleteSelected(host) },
                Modifier.padding(end = EditorSpacing.Margin),
            )
        }
    }
    MarkupStrokeRuler(state, pen, enabled)
}

@Composable
private fun MarkupStrokeRuler(state: MarkupToolState, pen: MarkupPen, enabled: Boolean) {
    var property by rememberSaveable { mutableStateOf(StrokeProperty.WIDTH) }
    Row(
        Modifier.padding(horizontal = EditorSpacing.Margin),
        horizontalArrangement = Arrangement.spacedBy(EditorSpacing.Gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StrokeProperty.entries.forEach { choice ->
            val value = rememberRulerNumber(choice.scale, choice.read(pen))
            EditorChip(
                stringResource(choice.label),
                { property = choice },
                behavior = ControlBehavior.Choice(choice == property),
                enabled = enabled,
                value = value.takeIf { choice == property },
                size = ChipSize.COMPACT_WITH_SYSTEM_TARGET,
            )
        }
    }
    AdjustmentRuler(
        key = property,
        value = property.read(pen),
        scale = property.scale,
        label = stringResource(property.label),
        enabled = enabled,
        onValueChange = { value -> state.changePen { property.write(it, value) } },
        onGestureStart = null,
        modifier = Modifier.padding(horizontal = EditorSpacing.Margin),
    )
}
