// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import java.util.Locale
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.core.video.sinceStart
import org.halogenos.apps.folio.ui.extensions.kotlin.time.toMillisecondClockTime

@Stable
internal class TimelineView(viewport: TimelineViewport = TimelineViewport.Fit) {
    var viewport by mutableStateOf(viewport)
        private set

    fun moveTo(target: TimelineViewport, geometry: TimelineGeometry) {
        viewport = geometry.within(target)
    }

    companion object {
        val Saver: Saver<TimelineView, LongArray> = Saver(
            save = { it.viewport.toSaved() },
            restore = { saved -> TimelineViewport.ofSaved(saved)?.let(::TimelineView) },
        )
    }
}

@Composable
internal fun rememberTimelineView(): TimelineView = rememberSaveable(saver = TimelineView.Saver) { TimelineView() }

internal fun SourceTime.clockText(locale: Locale): String = sinceStart.clockText(locale)

internal fun MediaDuration.clockText(locale: Locale): String = duration.toMillisecondClockTime(locale)

@Composable
@ReadOnlyComposable
internal fun currentLocale(): Locale = LocalConfiguration.current.locales[0]
