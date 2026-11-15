// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.ui.controls

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.ui.AppIconImage
import org.halogenos.apps.folio.ui.R

@Composable
fun CompareButton(enabled: Boolean, comparing: Boolean, onCompare: (Boolean) -> Unit) {
    val compare by rememberUpdatedState(onCompare)
    val description = stringResource(R.string.show_original)
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(touchTarget)
            .clip(CircleShape)
            .background(if (comparing) colors.primaryContainer else Color.Transparent)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                role = Role.Button
                this.selected = comparing
                if (enabled) {
                    onClick {
                        compare(!comparing)
                        true
                    }
                } else {
                    disabled()
                }
            }
            .onKeyEvent { event ->
                val held = enabled && (event.key == Key.Spacebar || event.key == Key.Enter)
                if (held) compare(event.type == KeyEventType.KeyDown)
                held
            }
            .focusable(enabled)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                try {
                    detectTapGestures(
                        onPress = {
                            compare(true)
                            try {
                                tryAwaitRelease()
                            } finally {
                                compare(false)
                            }
                        },
                    )
                } finally {
                    compare(false)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val tint = when {
            comparing -> colors.onPrimaryContainer
            enabled -> Color.White
            else -> Color.White.copy(alpha = DISABLED_CONTENT_ALPHA)
        }
        AppIconImage(AppIcon.COMPARE, tint = tint)
    }
}
