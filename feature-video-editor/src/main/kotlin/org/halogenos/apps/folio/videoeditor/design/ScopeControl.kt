// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

internal val LocalScopeControl = staticCompositionLocalOf<(@Composable () -> Unit)?> { null }

@Composable
internal fun ScopeControlSlot() {
    LocalScopeControl.current?.invoke()
}
