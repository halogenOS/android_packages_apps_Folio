// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.halogenos.apps.folio.inspection.FrameInspection

@Composable
internal fun InspectionSurface(inspection: FrameInspection, modifier: Modifier = Modifier) {
    val state by inspection.state.collectAsStateWithLifecycle()
    key(inspection) {
        AndroidView(
            factory = inspection::createOutputs,
            update = { it.videoSize = state.size },
            modifier = if (state.holding == null) modifier else modifier.keepScreenOn(),
        )
    }
}
