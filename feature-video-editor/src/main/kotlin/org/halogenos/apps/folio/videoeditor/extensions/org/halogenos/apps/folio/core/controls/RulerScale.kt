// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.extensions.org.halogenos.apps.folio.core.controls

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import org.halogenos.apps.folio.core.controls.RulerScale
import org.halogenos.apps.folio.core.video.MediaDuration

internal val MediaDuration.rulerValue: Int get() = Math.toIntExact(us)

internal fun MediaDuration.Companion.fromRulerValue(value: Int) = MediaDuration(value.toLong())

internal fun RulerScale.Companion.secondsOver(range: ClosedRange<MediaDuration>, step: Duration) = RulerScale(
    range.start.rulerValue..range.endInclusive.rulerValue,
    step = Math.toIntExact(step.inWholeMicroseconds),
    unit = Math.toIntExact(1.seconds.inWholeMicroseconds),
)
