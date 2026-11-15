// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.inspection.extensions.android.media

import android.media.MediaTimestamp
import kotlin.time.Duration.Companion.nanoseconds
import org.halogenos.apps.folio.core.video.ClockAnchor
import org.halogenos.apps.folio.core.video.SourceTime

fun MediaTimestamp.toClockAnchor(): ClockAnchor? =
    takeIf { it != MediaTimestamp.TIMESTAMP_UNKNOWN }
        ?.let { ClockAnchor(SourceTime(anchorMediaTimeUs), anchorSystemNanoTime.nanoseconds, mediaClockRate) }
