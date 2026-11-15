// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview

import android.view.Surface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.engine.preview.video.VideoLane
import org.halogenos.apps.folio.engine.preview.view.PlanView

internal sealed interface Attachment {
    data object Detached : Attachment

    data class Attached(val view: PlanView, val surface: Surface, val size: PixelSize) : Attachment
}

internal val PlanView.attachment: Attachment
    get() {
        val shownOn = surface ?: return Attachment.Detached
        return size?.let { Attachment.Attached(this, shownOn, it) } ?: Attachment.Detached
    }

internal enum class Motion {
    PAUSED,
    PLAYING,
    RESUMING_ON_ATTACH,
}

internal class PreviewSession(val lane: VideoLane, val attached: Attachment.Attached) {
    val scope = CoroutineScope(lane.scope.coroutineContext + Job(lane.scope.coroutineContext.job))

    val active: Boolean get() = scope.isActive

    suspend fun awaitEnd() = scope.coroutineContext.job.join()

    fun end() = scope.cancel()
}
