// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.transport

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.keepScreenOn
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.halogenos.apps.folio.engine.preview.PreviewTransport

@Composable
internal fun KeepScreenOnWhilePlaying(transport: PreviewTransport<*>?) {
    val playing by remember(transport) { transport?.state?.map { it.playing } ?: flowOf(false) }
        .collectAsState(initial = false)
    if (playing) Spacer(Modifier.keepScreenOn())
}
