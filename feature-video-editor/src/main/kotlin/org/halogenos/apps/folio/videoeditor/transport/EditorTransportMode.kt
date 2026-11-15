// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.transport

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.flow.StateFlow
import org.halogenos.apps.folio.core.video.TimePoint
import org.halogenos.apps.folio.engine.preview.PreviewClocks
import org.halogenos.apps.folio.engine.preview.PreviewTransport

@Composable
internal fun <T : TimePoint<T>> rememberTransportMode(
    clocks: PreviewClocks?,
    mode: (PreviewClocks) -> PreviewTransport<T>,
    active: Boolean,
    position: StateFlow<T>,
): PreviewTransport<T>? {
    val switched = clocks?.takeIf { active }?.let(mode)
    LaunchedEffect(switched) {
        switched?.selectMode(position.value)
    }
    return switched
}
