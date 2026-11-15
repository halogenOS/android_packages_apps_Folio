// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.ui.AppIconImage
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.tools.Availability
import org.halogenos.apps.folio.videoeditor.tools.ToolKey
import org.halogenos.apps.folio.videoeditor.tools.ToolTab
import org.halogenos.apps.folio.videoeditor.tools.text

private val PillWidth = 56.dp
private val PillHeight = 32.dp
private val DotSize = 10.dp
private val DotRing = 2.dp
private val BadgeSize = 16.dp
private val BadgeIconSize = 10.dp
private val EditDotOffset = DpOffset(12.dp, (-10).dp)
private val LockBadgeOffset = DpOffset(12.dp, 9.dp)

@Composable
internal fun ToolTabBar(
    tabs: List<ToolTab>,
    selected: ToolKey,
    enabled: Boolean,
    onSelect: (ToolKey) -> Unit,
    modifier: Modifier = Modifier,
) {
    FontScaleLimit {
        BoxWithConstraints(modifier.fillMaxWidth()) {
            val columnWidth = maxOf(maxWidth / tabs.size, EditorSpacing.Target)
            val scroll = rememberScrollState()
            Row(Modifier.fadingEdges(scroll, FadeAxis.HORIZONTAL).horizontalScroll(scroll)) {
                tabs.forEach { tab ->
                    ToolTabItem(tab, tab.key == selected, enabled, { onSelect(tab.key) }, Modifier.width(columnWidth))
                }
            }
        }
    }
}

@Composable
private fun ToolTabItem(tab: ToolTab, selected: Boolean, enabled: Boolean, onSelect: () -> Unit, modifier: Modifier) {
    val label = stringResource(tab.descriptor.label)
    val edited = stringResource(R.string.video_editor_tab_edited).takeIf { tab.edited }
    val locked = Availability.Restricted.text().takeIf { tab.locked }
    val state = listOfNotNull(edited, locked).joinToString(", ")
    val pill by animateColorAsState(
        if (selected) EditorColors.selected else Color.Transparent,
        tween(EditorMotion.SELECT_MS),
        label = "pill",
    )
    val tint = if (selected) EditorColors.onSelected else EditorColors.contentVariant
    Column(
        modifier
            .fillMaxHeight()
            .selectable(
                selected,
                remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                role = Role.Tab,
                onClick = onSelect,
            )
            .semantics {
                contentDescription = label
                if (state.isNotEmpty()) stateDescription = state
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier.size(PillWidth, PillHeight).clip(EditorShapes.Control).background(pill),
            contentAlignment = Alignment.Center,
        ) {
            AppIconImage(tab.descriptor.icon, size = EditorSpacing.IconSize, tint = tint)
            if (tab.edited) EditDot(Modifier.offset(EditDotOffset.x, EditDotOffset.y))
            if (tab.locked) LockBadge(Modifier.offset(LockBadgeOffset.x, LockBadgeOffset.y))
        }
        Text(
            label,
            style = EditorType.Caption.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal),
            color = if (selected) EditorColors.content else EditorColors.contentVariant,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun EditDot(modifier: Modifier) {
    Box(
        modifier
            .size(DotSize)
            .background(EditorColors.accent, CircleShape)
            .border(DotRing, EditorColors.dock, CircleShape),
    )
}

@Composable
private fun LockBadge(modifier: Modifier) {
    Box(modifier.size(BadgeSize).background(EditorColors.raised, CircleShape), contentAlignment = Alignment.Center) {
        AppIconImage(AppIcon.LOCK, size = BadgeIconSize, tint = EditorColors.content)
    }
}
