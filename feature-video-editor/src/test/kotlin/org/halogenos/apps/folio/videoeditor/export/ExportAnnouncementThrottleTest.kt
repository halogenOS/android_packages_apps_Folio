// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.export

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import org.halogenos.apps.folio.core.time.MonotonicClock
import org.halogenos.apps.folio.core.time.MonotonicTime
import org.halogenos.apps.folio.engine.export.progress.ExportStage
import org.halogenos.apps.folio.engine.export.progress.ExportTimeLeft
import org.junit.Assert.assertEquals
import org.junit.Test

class ExportAnnouncementThrottleTest {
    private var now = MonotonicTime(0)
    private val throttle = ExportAnnouncementThrottle(MonotonicClock { now })

    @Test
    fun changedProgressIsDueLaterAndAnnouncedOnceItIsQuiet() {
        assertEquals(AnnouncementDecision.Announce, throttle.decide(progress()))
        advance(9_999.milliseconds)
        assertEquals(AnnouncementDecision.DueIn(1.milliseconds), throttle.decide(progress(ExportStage.VIDEO)))
        advance(1.milliseconds)
        assertEquals(AnnouncementDecision.Announce, throttle.decide(progress(ExportStage.VIDEO)))
        advance(20.seconds)
        assertEquals(AnnouncementDecision.Unchanged, throttle.decide(progress(ExportStage.VIDEO)))
    }

    @Test
    fun timeRestartAndHeatChangesShareTheThrottle() {
        val seconds = ExportTimeLeft.Seconds(40)
        assertEquals(AnnouncementDecision.Announce, throttle.decide(progress()))
        advance(10.seconds)
        assertEquals(AnnouncementDecision.Announce, throttle.decide(progress(timeLeft = seconds)))
        advance(10.seconds)
        assertEquals(AnnouncementDecision.Announce, throttle.decide(progress(timeLeft = seconds, restarting = true)))
        advance(10.seconds)
        assertEquals(
            AnnouncementDecision.Announce,
            throttle.decide(progress(timeLeft = seconds, restarting = true, hot = true)),
        )
    }

    @Test
    fun stoppingIsAnAnnouncementOfItsOwn() {
        assertEquals(AnnouncementDecision.Announce, throttle.decide(progress()))
        advance(10.seconds)
        assertEquals(AnnouncementDecision.Announce, throttle.decide(ExportAnnouncement.Stopping))
        assertEquals(AnnouncementDecision.Unchanged, throttle.decide(ExportAnnouncement.Stopping))
    }

    @Test
    fun aFailureIsAnnouncedAtOnce() {
        assertEquals(AnnouncementDecision.Announce, throttle.decide(progress()))
        assertEquals(AnnouncementDecision.Announce, throttle.decide(ExportAnnouncement.Failed))
    }

    private fun advance(by: Duration) {
        now += by
    }

    private fun progress(
        stage: ExportStage = ExportStage.PREPARING,
        timeLeft: ExportTimeLeft = ExportTimeLeft.Warming,
        restarting: Boolean = false,
        hot: Boolean = false,
    ) = ExportAnnouncement.Progress(stage, timeLeft, restarting, hot)
}
