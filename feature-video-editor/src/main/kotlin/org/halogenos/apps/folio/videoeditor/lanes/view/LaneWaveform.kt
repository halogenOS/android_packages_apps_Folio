// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.lanes.view

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.ceil
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.core.video.sinceStart
import org.halogenos.apps.folio.dsp.audio.PeakWindows
import org.halogenos.apps.folio.dsp.audio.WaveformBuilder
import org.halogenos.apps.folio.media.audio.analysis.AudioAnalysisState
import org.halogenos.apps.folio.videoeditor.lanes.StripLaneAxis

private val FULL_SCALE = -Short.MIN_VALUE.toFloat()
private const val COLUMN_STROKE_PX = 1.5f
private const val CUT_OUT_ALPHA = 0.35f

internal const val WAVEFORM_SHARE = 0.45f

internal const val INNER_WAVEFORM_SHARE = 0.35f

internal class ChannelPeaks(val minimum: ShortArray, val maximum: ShortArray) {
    init {
        require(minimum.isNotEmpty() && minimum.size == maximum.size) { "Peaks cover the same channels" }
    }

    infix fun covering(other: ChannelPeaks) = ChannelPeaks(
        ShortArray(minimum.size) { minOf(minimum[it], other.minimum[it]) },
        ShortArray(maximum.size) { maxOf(maximum[it], other.maximum[it]) },
    )
}

internal class PeakRangeIndex(peaks: PeakWindows) {
    private val levels = levelsAbove(
        List(peaks.windows) { window ->
            ChannelPeaks(
                ShortArray(peaks.channels.value) { peaks.minimum(window, it) },
                ShortArray(peaks.channels.value) { peaks.maximum(window, it) },
            )
        },
    )

    val windows: Int get() = levels.first().size

    fun peaks(windows: IntRange): ChannelPeaks {
        require(!windows.isEmpty() && windows.first >= 0 && windows.last < this.windows) { "No peaks in $windows" }
        var first = windows.first
        var end = windows.last + 1
        var level = 0
        var result: ChannelPeaks? = null
        while (first < end) {
            if (first % 2 == 1) result = levels[level][first++].let { result?.covering(it) ?: it }
            if (end % 2 == 1) result = levels[level][--end].let { result?.covering(it) ?: it }
            first /= 2
            end /= 2
            level++
        }
        return checkNotNull(result)
    }

    fun windowsOver(start: MediaDuration, end: MediaDuration): IntRange {
        require(end > start) { "Peaks cover a positive length" }
        return windowAt(start).coerceAtLeast(0)..minOf(windowAt(end - MediaDuration(1)), windows - 1)
    }

    private fun windowAt(offset: MediaDuration): Int = offset.floorDiv(WaveformBuilder.WINDOW).toInt()

    private fun levelsAbove(windows: List<ChannelPeaks>): List<List<ChannelPeaks>> =
        generateSequence(windows) { below ->
            below.takeIf { it.size > 1 }?.chunked(2) { pair -> pair.reduce(ChannelPeaks::covering) }
        }.toList()
}

@Composable
internal fun rememberPeakIndex(state: AudioAnalysisState): PeakRangeIndex? {
    val peaks = (state as? AudioAnalysisState.Ready)?.analysis?.peaks
    return remember(peaks) { peaks?.let(::PeakRangeIndex) }
}

internal fun DrawScope.drawPeakColumn(
    x: Float,
    peaks: ChannelPeaks,
    gain: Float,
    color: Color,
    share: Float = WAVEFORM_SHARE,
) {
    val band = size.height / peaks.minimum.size
    for (channel in peaks.minimum.indices) {
        val center = band * (channel + 0.5f)
        val amplitude = band * share
        fun yAt(level: Short) = center - (level / FULL_SCALE * gain).coerceIn(-1f, 1f) * amplitude
        drawLine(
            color,
            Offset(x, yAt(peaks.maximum[channel])),
            Offset(x, yAt(peaks.minimum[channel])),
            strokeWidth = COLUMN_STROKE_PX,
        )
    }
}

internal fun DrawScope.drawSourceWaveform(
    axis: StripLaneAxis,
    peaks: PeakRangeIndex,
    color: Color,
    gain: (SourceTime) -> Float? = { 1f },
) {
    for (pixel in 0 until ceil(size.width).toInt()) {
        val first = axis.timeAt(pixel.toFloat())
        val last = axis.timeAt(pixel + 1f)
        if (last <= first) continue
        val windows = peaks.windowsOver(first.sinceStart, last.sinceStart)
        if (windows.isEmpty()) continue
        val column = peaks.peaks(windows)
        when (val factor = gain(first + (last - first) / 2)) {
            null -> drawPeakColumn(pixel + 0.5f, column, 1f, color.copy(alpha = CUT_OUT_ALPHA))
            else -> drawPeakColumn(pixel + 0.5f, column, factor, color)
        }
    }
}
