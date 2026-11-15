// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.output

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.ModuleRegistry
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.output.OutputPreset
import org.halogenos.apps.folio.edit.output.OutputResolution
import org.halogenos.apps.folio.edit.output.asCustom
import org.halogenos.apps.folio.edit.video.VideoCuts
import org.halogenos.apps.folio.ui.AppTheme
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.screen.EditorFixtures
import org.halogenos.apps.folio.videoeditor.screen.EditorRule
import org.halogenos.apps.folio.videoeditor.screen.radioChoice
import org.halogenos.apps.folio.videoeditor.tools.FixedToolHost
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain

class OutputRowsTest {
    private val compose: EditorRule = createAndroidComposeRule<ComponentActivity>()
    private val fixtures = EditorFixtures(compose)
    private val registry = ModuleRegistry(emptyList())

    @get:Rule val rules: RuleChain = RuleChain.outerRule(fixtures).around(compose)

    @Test
    fun thePresetsAreRadioButtonsAndCustomStartsFromTheResolvedOutput() {
        val (host, writable) = outputOfFixtureVideo(OutputPreset.Original)
        val start = writable.output.settings.asCustom(host.facts.video.codec)
        compose.setContent { AppTheme(dark = true) { OutputPresetRow(host, start) } }

        compose.onNode(radioChoice(fixtures.text(R.string.video_save_original_quality))).assertIsSelected()
        compose.onNode(radioChoice(fixtures.text(R.string.video_save_custom))).performClick().assertIsSelected()
        assertEquals(start, host.output.value)
    }

    @Test
    fun anUpscaledSizeOffersTheUpscalingChoicesAndAnHonestNote() {
        val (host, writable) = outputOfFixtureVideo(OutputPreset.Custom())
        val larger = writable.shortSideChoices.filterNotNull().first { it > writable.originalShortSide }
        compose.setContent { AppTheme(dark = true) { CustomOutputRows(host, writable, resolving = false) } }

        val note = fixtures.text(R.string.video_save_upscale_note)
        compose.onNodeWithText(note).assertDoesNotExist()
        compose.onNode(radioChoice(fixtures.text(R.string.video_save_short_side, larger.pixels)))
            .performClick()
            .assertIsSelected()
        compose.onNodeWithText(note).assertIsDisplayed()
        compose.onNode(radioChoice(fixtures.text(R.string.video_save_upscale_sharper)))
            .performClick()
            .assertIsSelected()
    }

    private fun outputOfFixtureVideo(preset: OutputPreset): Pair<FixedToolHost, OutputResolution.Writable> {
        val content = fixtures.video()
        val source = runBlocking { fixtures.services.sources.read(content) }
        val requests = runBlocking { fixtures.services.saving.requestsFor(source, registry) }
        val document = VideoDocument(VideoCuts(source.facts.duration))
        val host = FixedToolHost(source.facts, registry, document, EditScope.Whole, preset)
        return host to requests.resolution(document, preset) as OutputResolution.Writable
    }
}
