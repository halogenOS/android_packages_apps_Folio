// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.ui.AppIconImage
import org.halogenos.apps.folio.ui.R as UiR

private val chromeBackground = Color.Black.copy(alpha = 0.65f)
internal val chromeContent = Color.White
private val disabledChromeContent = chromeContent.copy(alpha = 0.35f)
internal val chromeButtonSize = 48.dp

internal enum class ViewerCommand(@param:StringRes val label: Int) {
    INFORMATION(UiR.string.information),
    WALLPAPER(R.string.wallpaper),
    ZOOM_IN(R.string.zoom_in),
    ZOOM_OUT(R.string.zoom_out),
    VIEW_MOTION(R.string.view_motion),
    VIEW_STILL(R.string.view_still),
    OPEN_WITH(R.string.open_with),
}

internal class ChromeButton(
    val icon: AppIcon,
    @param:StringRes val label: Int,
    val enabled: Boolean = true,
    val selected: Boolean = false,
    val onClick: () -> Unit,
)

internal class ChromeState(val interactive: Boolean, val onInteraction: () -> Unit)

@Composable
internal fun ViewerTopBar(
    title: String?,
    chrome: ChromeState,
    commands: List<ViewerCommand>,
    menuOpen: Boolean,
    onMenu: (Boolean) -> Unit,
    onCommand: (ViewerCommand) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.chrome(chrome).statusBarsPadding().padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ViewerButton(ChromeButton(AppIcon.CLOSE, UiR.string.close, onClick = onClose), chrome)
        Box(Modifier.weight(1f)) {
            title?.let { Text(it, color = chromeContent, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        Box {
            ViewerButton(ChromeButton(AppIcon.MORE, R.string.more) { onMenu(true) }, chrome)
            DropdownMenu(expanded = menuOpen, onDismissRequest = { onMenu(false) }) {
                commands.forEach { command ->
                    DropdownMenuItem(text = { Text(stringResource(command.label)) }, onClick = { onCommand(command) })
                }
            }
        }
    }
}

@Composable
internal fun ViewerBottomBar(buttons: List<ChromeButton>, chrome: ChromeState, modifier: Modifier = Modifier) {
    Row(
        modifier.chrome(chrome).navigationBarsPadding().padding(bottom = 12.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        buttons.forEach { ViewerButton(it, chrome) }
    }
}

internal fun Modifier.chrome(chrome: ChromeState): Modifier =
    then(if (chrome.interactive) Modifier else Modifier.clearAndSetSemantics {})
        .fillMaxWidth()
        .background(chromeBackground)

@Composable
internal fun chromeTint(enabled: Boolean, selected: Boolean = false): Color = when {
    !enabled -> disabledChromeContent
    selected -> MaterialTheme.colorScheme.primary
    else -> chromeContent
}

@Composable
internal fun ViewerButton(button: ChromeButton, chrome: ChromeState) {
    val tint = chromeTint(button.enabled, button.selected)
    if (!chrome.interactive) {
        Box(Modifier.size(chromeButtonSize), contentAlignment = Alignment.Center) {
            AppIconImage(button.icon, tint = tint)
        }
        return
    }
    val description = stringResource(button.label)
    IconButton(
        onClick = {
            chrome.onInteraction()
            button.onClick()
        },
        modifier = Modifier.semantics { contentDescription = description },
        enabled = button.enabled,
    ) {
        AppIconImage(button.icon, tint = tint)
    }
}
