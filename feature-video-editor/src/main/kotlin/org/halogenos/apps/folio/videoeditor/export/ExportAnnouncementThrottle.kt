// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.export

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import org.halogenos.apps.folio.core.time.MonotonicClock
import org.halogenos.apps.folio.core.time.MonotonicTime
import org.halogenos.apps.folio.engine.export.progress.ExportStage
import org.halogenos.apps.folio.engine.export.progress.ExportTimeLeft
import org.halogenos.apps.folio.videoeditor.state.EditorState

private val QUIET_BETWEEN_ANNOUNCEMENTS = 10.seconds

internal sealed interface ExportAnnouncement {
    data class Progress(
        val stage: ExportStage,
        val timeLeft: ExportTimeLeft,
        val restarting: Boolean,
        val hot: Boolean,
    ) : ExportAnnouncement

    data object Stopping : ExportAnnouncement

    data object Failed : ExportAnnouncement
}

internal val EditorState.Export.announcement: ExportAnnouncement
    get() = when (this) {
        is EditorState.Exporting ->
            ExportAnnouncement.Progress(progress.stage, progress.timeLeft, progress.restarting, progress.hot)
        is EditorState.Stopping -> ExportAnnouncement.Stopping
        is EditorState.Failed -> ExportAnnouncement.Failed
    }

internal sealed interface AnnouncementDecision {
    data object Announce : AnnouncementDecision

    data object Unchanged : AnnouncementDecision

    data class DueIn(val wait: Duration) : AnnouncementDecision {
        init {
            require(wait.isPositive()) { "An announcement is due after some time" }
        }
    }
}

internal class ExportAnnouncementThrottle(private val clock: MonotonicClock) {
    private var announced: ExportAnnouncement? = null
    private var announcedAt: MonotonicTime? = null

    fun decide(next: ExportAnnouncement): AnnouncementDecision {
        val now = clock.now()
        if (next == announced) return AnnouncementDecision.Unchanged
        val quiet = announcedAt?.let { now - it }
        if (next == ExportAnnouncement.Failed || quiet == null || quiet >= QUIET_BETWEEN_ANNOUNCEMENTS) {
            announced = next.takeUnless { it == ExportAnnouncement.Failed }
            announcedAt = now
            return AnnouncementDecision.Announce
        }
        return AnnouncementDecision.DueIn(QUIET_BETWEEN_ANNOUNCEMENTS - quiet)
    }
}
