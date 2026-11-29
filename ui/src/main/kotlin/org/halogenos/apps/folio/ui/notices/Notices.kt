// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.ui.notices

import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.AccessibilityManager
import androidx.compose.ui.platform.LocalAccessibilityManager
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay

private val noticeDuration = 5.seconds

@Stable
class Notices {
    private val state = SnackbarHostState()

    suspend fun show(message: String, action: String? = null): SnackbarResult =
        state.showSnackbar(message, action, duration = SnackbarDuration.Indefinite)

    @Composable
    fun Host(modifier: Modifier = Modifier, snackbar: @Composable (SnackbarData) -> Unit = { Snackbar(it) }) {
        val shown = state.currentSnackbarData
        val accessibility = LocalAccessibilityManager.current
        LaunchedEffect(shown) {
            shown ?: return@LaunchedEffect
            delay(accessibility.timeoutOf(shown))
            shown.dismiss()
        }
        SnackbarHost(state, modifier, snackbar)
    }
}

private fun AccessibilityManager?.timeoutOf(notice: SnackbarData): Duration {
    val millis = noticeDuration.inWholeMilliseconds
    val recommended = this?.calculateRecommendedTimeoutMillis(
        millis,
        containsText = true,
        containsControls = notice.visuals.actionLabel != null,
    )
    return (recommended ?: millis).milliseconds
}
