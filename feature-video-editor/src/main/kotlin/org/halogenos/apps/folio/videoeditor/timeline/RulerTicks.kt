// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import java.text.NumberFormat
import java.util.Locale
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.core.video.sinceStart
import org.halogenos.apps.folio.ui.extensions.kotlin.time.toClockTime

private val SECOND = MediaDuration.ofSeconds(1)
private const val MAX_RULER_TICKS = 400

internal data class TimeRulerScale(val major: MediaDuration, val minor: MediaDuration) {
    init {
        require(!minor.isZero && (major % minor).isZero) { "Major ticks fall on minor ticks" }
    }

    val labelsTenths: Boolean get() = major < SECOND

    companion object {
        private val scales = listOf(
            TimeRulerScale(MediaDuration.ofMilliseconds(100), MediaDuration.ofMilliseconds(20)),
            TimeRulerScale(MediaDuration.ofMilliseconds(200), MediaDuration.ofMilliseconds(50)),
            TimeRulerScale(MediaDuration.ofMilliseconds(500), MediaDuration.ofMilliseconds(100)),
            TimeRulerScale(MediaDuration.ofSeconds(1), MediaDuration.ofMilliseconds(200)),
            TimeRulerScale(MediaDuration.ofSeconds(2), MediaDuration.ofMilliseconds(500)),
            TimeRulerScale(MediaDuration.ofSeconds(5), MediaDuration.ofSeconds(1)),
            TimeRulerScale(MediaDuration.ofSeconds(10), MediaDuration.ofSeconds(2)),
            TimeRulerScale(MediaDuration.ofSeconds(15), MediaDuration.ofSeconds(5)),
            TimeRulerScale(MediaDuration.ofSeconds(30), MediaDuration.ofSeconds(5)),
            TimeRulerScale(MediaDuration.ofSeconds(60), MediaDuration.ofSeconds(10)),
            TimeRulerScale(MediaDuration.ofSeconds(120), MediaDuration.ofSeconds(30)),
            TimeRulerScale(MediaDuration.ofSeconds(300), MediaDuration.ofSeconds(60)),
            TimeRulerScale(MediaDuration.ofSeconds(600), MediaDuration.ofSeconds(120)),
            TimeRulerScale(MediaDuration.ofSeconds(900), MediaDuration.ofSeconds(300)),
            TimeRulerScale(MediaDuration.ofSeconds(1_800), MediaDuration.ofSeconds(300)),
            TimeRulerScale(MediaDuration.ofSeconds(3_600), MediaDuration.ofSeconds(600)),
        )

        fun finestFitting(
            visible: MediaDuration,
            axisWidthPx: Float,
            gapPx: Float,
            labelWidthPx: (TimeRulerScale) -> Float,
        ): TimeRulerScale {
            require(!visible.isZero && axisWidthPx > 0f) { "A ruler needs a visible span and a width" }
            return scales.firstOrNull { scale -> scale.major / visible * axisWidthPx >= labelWidthPx(scale) + gapPx }
                ?: scales.last()
        }
    }
}

internal data class RulerTick(val time: SourceTime, val major: Boolean)

internal fun rulerTicks(visible: SourceInterval, scale: TimeRulerScale): List<RulerTick> {
    val minor = scale.minor.us
    val first = (visible.start.us + minor - 1) / minor * minor
    return generateSequence(first) { it + minor }
        .takeWhile { it <= visible.end.us }
        .take(MAX_RULER_TICKS)
        .map { RulerTick(SourceTime(it), it % scale.major.us == 0L) }
        .toList()
}

internal fun rulerLabel(time: SourceTime, scale: TimeRulerScale, locale: Locale): String {
    val clock = time.sinceStart.duration.toClockTime(locale)
    return if (scale.labelsTenths) clock + tenthsOfSecond(locale).format(time.sinceStart.inSeconds) else clock
}

private fun tenthsOfSecond(locale: Locale): NumberFormat = NumberFormat.getNumberInstance(locale).apply {
    maximumIntegerDigits = 0
    minimumFractionDigits = 1
    maximumFractionDigits = 1
}

internal fun labelNearFlag(
    label: ClosedFloatingPointRange<Float>,
    flag: ClosedFloatingPointRange<Float>,
    gapPx: Float,
): Boolean = label.start < flag.endInclusive + gapPx && label.endInclusive > flag.start - gapPx

internal fun labelsNearFlag(
    labels: List<ClosedFloatingPointRange<Float>>,
    flag: ClosedFloatingPointRange<Float>?,
    gapPx: Float,
): Set<Int> = flag?.let { labels.indices.filterTo(HashSet()) { labelNearFlag(labels[it], flag, gapPx) } }.orEmpty()
