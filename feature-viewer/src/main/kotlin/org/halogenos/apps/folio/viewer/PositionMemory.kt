// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.store.positions.PlaybackPositions
import org.halogenos.apps.folio.store.settings.ViewerSettings

private val restartsNearEnd = MediaDuration.ofSeconds(1)

internal class PositionMemory(
    private val positions: PlaybackPositions,
    private val video: Uri,
    private val settings: StateFlow<ViewerSettings>,
    private val scope: CoroutineScope,
) {
    private val failed = MutableStateFlow(false)

    val writeFailed: StateFlow<Boolean> = failed.asStateFlow()

    private val enabled: Boolean get() = settings.value.rememberPosition

    suspend fun startOf(end: SourceTime): SourceTime =
        video.takeIf { enabled }?.let { positions.get(it) }?.takeIf { it + restartsNearEnd < end } ?: SourceTime.START

    fun keep(position: SourceTime, end: SourceTime) {
        if (!enabled) return
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            val written = if (position < end) positions.save(video, position) else positions.forget(video)
            failed.value = !written
        }
    }
}
