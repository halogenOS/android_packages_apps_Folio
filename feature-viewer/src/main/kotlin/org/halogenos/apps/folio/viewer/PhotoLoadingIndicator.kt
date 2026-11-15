// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

private val quietWait = 400.milliseconds
private const val FADE_IN_MILLIS = 200

@Composable
internal fun PhotoLoadingIndicator() {
    val opacity = remember { Animatable(0f) }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(quietWait)
        shown = true
        opacity.animateTo(1f, tween(FADE_IN_MILLIS, easing = LinearEasing))
    }
    if (shown) CircularProgressIndicator(Modifier.graphicsLayer { alpha = opacity.value }, color = Color.White)
}
