// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

class HeaderNavigation(val icon: AppIcon, @param:StringRes val label: Int, val onClick: () -> Unit) {
    companion object {
        fun back(onClick: () -> Unit) = HeaderNavigation(AppIcon.BACK, R.string.back, onClick)
    }
}

@Composable
fun ScreenHeader(
    title: String,
    navigation: HeaderNavigation? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().padding(
            start = if (navigation == null) 16.dp else 4.dp,
            end = 4.dp,
            top = 4.dp,
            bottom = 4.dp,
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        navigation?.let { IconAction(it.icon, it.label, onClick = it.onClick) }
        Text(
            title,
            Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
}

@Composable
fun IconAction(icon: AppIcon, @StringRes label: Int, enabled: Boolean = true, onClick: () -> Unit) {
    val description = stringResource(label)
    IconButton(onClick, Modifier.semantics { contentDescription = description }, enabled = enabled) {
        AppIconImage(icon)
    }
}
