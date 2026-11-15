// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.workspace

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import java.util.Locale
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.core.video.sinceStart
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.edit.video.TrimBlocker
import org.halogenos.apps.folio.ui.R as UiR
import org.halogenos.apps.folio.ui.edit.exactVideoTime
import org.halogenos.apps.folio.ui.edit.parseVideoTime
import org.halogenos.apps.folio.ui.extensions.kotlin.time.toMillisecondClockTime
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.design.DialogAction
import org.halogenos.apps.folio.videoeditor.design.DialogEmphasis
import org.halogenos.apps.folio.videoeditor.design.EditorColors
import org.halogenos.apps.folio.videoeditor.design.EditorDialog
import org.halogenos.apps.folio.videoeditor.design.EditorSpacing
import org.halogenos.apps.folio.videoeditor.session.OpenedVideo
import org.halogenos.apps.folio.videoeditor.session.TrimOutcome

internal fun SourceFacts.typedFrame(text: String, locale: Locale): SourceTime? =
    parseVideoTime(text, locale)?.takeIf { it < end }?.let { frames.at(it).time }

@Composable
internal fun SectionListDialog(video: OpenedVideo, onClose: () -> Unit) {
    val document by video.document.collectAsState()
    val locale = LocalConfiguration.current.locales[0]
    EditorDialog(
        title = stringResource(R.string.video_editor_sections),
        onDismissRequest = onClose,
        actions = listOf(DialogAction(stringResource(UiR.string.close), onClose)),
    ) {
        document.cuts.sections.forEachIndexed { index, section ->
            TextButton(
                onClick = {
                    video.select(section.source)
                    onClose()
                },
                modifier = Modifier.fillMaxWidth()
                    .padding(horizontal = EditorSpacing.Margin)
                    .heightIn(min = EditorSpacing.Target),
            ) {
                Column(Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.video_editor_section, index + 1))
                    Row(horizontalArrangement = Arrangement.spacedBy(EditorSpacing.Gap)) {
                        Text(
                            stringResource(
                                R.string.video_editor_section_span,
                                section.visible.start.sinceStart.duration.toMillisecondClockTime(locale),
                                section.visible.end.sinceStart.duration.toMillisecondClockTime(locale),
                            ),
                        )
                        Text(
                            stringResource(
                                if (section.removed) R.string.video_editor_section_removed
                                else R.string.video_editor_section_kept,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ExactTimesDialog(video: OpenedVideo, onClose: () -> Unit, onTrimmed: (start: SourceTime) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    var startText by rememberSaveable { mutableStateOf(exactVideoTime(video.document.value.cuts.start, locale)) }
    var endText by rememberSaveable { mutableStateOf(exactVideoTime(video.document.value.cuts.end, locale)) }
    var unreadable by rememberSaveable { mutableStateOf(false) }
    var blocked by rememberSaveable { mutableStateOf<TrimBlocker?>(null) }
    fun trim() {
        val start = parseVideoTime(startText, locale)
        val end = parseVideoTime(endText, locale)
        unreadable = start == null || end == null
        if (start == null || end == null) return
        val outcome = video.trim(start, end)
        blocked = (outcome as? TrimOutcome.Blocked)?.blocker
        if (outcome == TrimOutcome.Trimmed) onTrimmed(video.document.value.cuts.start)
        if (blocked == null) onClose()
    }
    val refused = unreadable || blocked != null
    EditorDialog(
        title = stringResource(R.string.video_editor_exact_times),
        onDismissRequest = onClose,
        actions = listOf(
            DialogAction(stringResource(UiR.string.cancel), onClose),
            DialogAction(stringResource(UiR.string.apply), ::trim, emphasis = DialogEmphasis.PRIMARY),
        ),
    ) {
        TimeField(startText, { startText = it }, R.string.video_editor_trim_start, refused)
        TimeField(endText, { endText = it }, R.string.video_editor_trim_end, refused)
        if (unreadable) FieldError(stringResource(R.string.video_editor_trim_unreadable))
        blocked?.let { FieldError(stringResource(it.message)) }
    }
}

@Composable
internal fun TypeTimeDialog(facts: SourceFacts, from: SourceTime, onShow: (SourceTime) -> Unit, onClose: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    var text by rememberSaveable { mutableStateOf(exactVideoTime(from, locale)) }
    var refused by rememberSaveable { mutableStateOf(false) }
    fun show() {
        val frame = facts.typedFrame(text, locale)
        refused = frame == null
        frame?.let {
            onShow(it)
            onClose()
        }
    }
    EditorDialog(
        title = stringResource(R.string.video_editor_type_time),
        onDismissRequest = onClose,
        actions = listOf(
            DialogAction(stringResource(UiR.string.cancel), onClose),
            DialogAction(stringResource(R.string.video_editor_show_time), ::show, emphasis = DialogEmphasis.PRIMARY),
        ),
        modifier = Modifier.imePadding(),
    ) {
        TimeField(text, { text = it }, R.string.video_editor_time_in_seconds, refused)
        if (refused) FieldError(stringResource(R.string.video_editor_time_refused))
    }
}

@Composable
private fun TimeField(value: String, onValueChange: (String) -> Unit, @StringRes label: Int, refused: Boolean) {
    OutlinedTextField(
        value,
        onValueChange,
        Modifier.fillMaxWidth().padding(horizontal = EditorSpacing.Margin),
        label = { Text(stringResource(label)) },
        isError = refused,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
}

@Composable
private fun FieldError(text: String) {
    Text(text, Modifier.padding(horizontal = EditorSpacing.Margin), color = EditorColors.destructive)
}

@get:StringRes
private val TrimBlocker.message: Int
    get() = when (this) {
        TrimBlocker.BEYOND_VIDEO -> R.string.video_editor_trim_beyond_video
        TrimBlocker.EMPTY -> R.string.video_editor_trim_end_before_start
        TrimBlocker.KEEPS_NO_PART, TrimBlocker.KEEPS_NO_FRAME -> R.string.video_editor_trim_nothing_left
    }
