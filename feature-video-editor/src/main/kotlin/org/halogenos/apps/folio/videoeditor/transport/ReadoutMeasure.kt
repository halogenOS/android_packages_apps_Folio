// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.transport

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import org.halogenos.apps.folio.ui.extensions.androidx.compose.ui.text.tabular

internal val ReadoutIndicatorGap = 8.dp

internal data class ReadoutTexts(val label: String, val lines: List<String>, val indicator: String?) {
    init {
        require(lines.isNotEmpty()) { "A readout shows a value" }
    }
}

internal data class ReadoutStyles(val label: TextStyle, val value: TextStyle, val indicator: TextStyle) {
    fun scaled(scale: Float) = ReadoutStyles(label.scaled(scale), value.scaled(scale), indicator.scaled(scale))
}

private fun TextStyle.scaled(scale: Float) = copy(fontSize = fontSize * scale)

internal class ReadoutMeasure(
    private val measurer: TextMeasurer,
    val styles: ReadoutStyles,
    private val indicatorGapPx: Int,
) {
    fun fit(room: IntSize, texts: ReadoutTexts): ReadoutFit =
        fitReadout(room, { withLabel(texts, it) }, { withoutLabel(texts, it) })

    private fun withLabel(texts: ReadoutTexts, scale: Float): IntSize =
        stack(listOf(firstLine(texts.label, styles.label, texts.indicator, scale)) + valueLines(texts.lines, scale))

    private fun withoutLabel(texts: ReadoutTexts, scale: Float): IntSize = stack(
        listOf(firstLine(texts.lines.first(), styles.value, texts.indicator, scale)) +
            valueLines(texts.lines.drop(1), scale),
    )

    private fun valueLines(lines: List<String>, scale: Float) = lines.map { line(it, styles.value, scale) }

    private fun firstLine(text: String, style: TextStyle, indicator: String?, scale: Float): IntSize {
        val first = line(text, style, scale)
        val mark = indicator?.let { line(it, styles.indicator, scale) } ?: return first
        return IntSize(first.width + indicatorGapPx + mark.width, maxOf(first.height, mark.height))
    }

    private fun line(text: String, style: TextStyle, scale: Float): IntSize =
        measurer.measure(text, style.scaled(scale), maxLines = 1, softWrap = false).size

    private fun stack(lines: List<IntSize>) = IntSize(lines.maxOf { it.width }, lines.sumOf { it.height })
}

@Composable
internal fun rememberReadoutMeasure(): ReadoutMeasure {
    val measurer = rememberTextMeasurer()
    val typography = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    return remember(measurer, typography, colors, density) {
        val trimmed = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both)
        ReadoutMeasure(
            measurer,
            ReadoutStyles(
                label = typography.labelSmall.copy(color = colors.onSurfaceVariant, lineHeightStyle = trimmed),
                value = typography.bodyMedium.copy(lineHeightStyle = trimmed).tabular(),
                indicator = typography.labelSmall.copy(color = colors.primary, lineHeightStyle = trimmed),
            ),
            with(density) { ReadoutIndicatorGap.roundToPx() },
        )
    }
}
