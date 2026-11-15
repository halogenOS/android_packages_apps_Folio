// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.export

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.halogenos.apps.folio.core.time.SystemMonotonicClock

internal data class ExportStatusText(val status: String?, val timeLeft: String? = null, val hot: String? = null)

@Composable
internal fun ExportAnnouncements(announcement: ExportAnnouncement, text: ExportStatusText) {
    val throttle = remember { ExportAnnouncementThrottle(SystemMonotonicClock) }
    var announced by remember { mutableStateOf<ExportStatusText?>(null) }
    LaunchedEffect(announcement, text) {
        var decision = throttle.decide(announcement)
        while (decision is AnnouncementDecision.DueIn) {
            delay(decision.wait)
            decision = throttle.decide(announcement)
        }
        if (decision == AnnouncementDecision.Announce) announced = text
    }
    LiveRegion(announced?.status)
    LiveRegion(announced?.timeLeft)
    LiveRegion(announced?.hot)
}

@Composable
private fun LiveRegion(text: String?) {
    Box(
        Modifier.size(1.dp).semantics {
            liveRegion = LiveRegionMode.Polite
            text?.let { contentDescription = it }
        },
    )
}
