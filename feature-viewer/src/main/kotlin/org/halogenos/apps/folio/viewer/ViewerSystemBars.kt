// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import android.view.WindowInsets
import android.view.WindowInsetsController
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect

private const val LIGHT_BARS =
    WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS

@Composable
internal fun ViewerSystemBars(hidden: Boolean) {
    val controller = LocalActivity.current?.window?.insetsController ?: return
    DisposableEffect(controller, hidden) {
        val appearance = controller.systemBarsAppearance
        controller.setSystemBarsAppearance(0, LIGHT_BARS)
        controller.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (hidden) controller.hide(WindowInsets.Type.systemBars()) else controller.show(WindowInsets.Type.systemBars())
        onDispose {
            controller.setSystemBarsAppearance(appearance, LIGHT_BARS)
            controller.show(WindowInsets.Type.systemBars())
        }
    }
}
