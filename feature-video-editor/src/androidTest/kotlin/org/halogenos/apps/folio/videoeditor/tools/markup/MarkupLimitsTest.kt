// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.markup

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.ModuleRegistry
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.document.partScope
import org.halogenos.apps.folio.edit.markup.MarkupPoint
import org.halogenos.apps.folio.edit.markup.MarkupShape
import org.halogenos.apps.folio.edit.output.OutputPreset
import org.halogenos.apps.folio.edit.tools.markup.MarkupAddition
import org.halogenos.apps.folio.edit.tools.markup.MarkupModule
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.edit.video.SplitResult
import org.halogenos.apps.folio.edit.video.VideoCuts
import org.halogenos.apps.folio.ui.AppTheme
import org.halogenos.apps.folio.ui.edit.MarkupPen
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.screen.EditorFixtures
import org.halogenos.apps.folio.videoeditor.screen.EditorRule
import org.halogenos.apps.folio.videoeditor.tools.FixedToolHost
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain

private const val PARTS = MarkupModule.MAX_PER_DOCUMENT / MarkupModule.MAX_PER_SCOPE + 1L

class MarkupLimitsTest {
    private val compose: EditorRule = createAndroidComposeRule<ComponentActivity>()
    private val fixtures = EditorFixtures(compose)
    private val registry = ModuleRegistry(listOf(MarkupModule))
    private val dot = MarkupPen().drawing(MarkupShape.PEN, listOf(MarkupPoint(5_000, 5_000)))

    @get:Rule val rules: RuleChain = RuleChain.outerRule(fixtures).around(compose)

    @Test
    fun aPartWithTheMostAnnotationsShowsItsLimitInPlaceOfTheColors() {
        val facts = fixtureFacts()
        val document = VideoDocument(VideoCuts(facts.duration)).filled(EditScope.Whole)
        show(facts, document, EditScope.Whole)

        compose.onNodeWithText(fixtures.text(R.string.video_markup_limit_scope)).assertIsDisplayed()
        compose.onNodeWithText(fixtures.text(R.string.video_markup_limit_document)).assertDoesNotExist()
    }

    @Test
    fun aVideoWithTheMostAnnotationsShowsItsLimitOnAnEmptyPart() {
        val facts = fixtureFacts()
        val parted = (1 until PARTS).fold(VideoDocument(VideoCuts(facts.duration))) { document, part ->
            val at = SourceTime.START + facts.duration * part / PARTS
            document.split(document.cuts.splitAt(facts.frames, at) as SplitResult.Splits)
        }
        val scopes = parted.cuts.sections.map { parted.cuts.partScope(it.source.start) }
        val document = scopes.dropLast(1).fold(parted) { filling, scope -> filling.filled(scope) }
        show(facts, document, scopes.last())

        compose.onNodeWithText(fixtures.text(R.string.video_markup_limit_document)).assertIsDisplayed()
        compose.onNodeWithText(fixtures.text(R.string.video_markup_limit_scope)).assertDoesNotExist()
    }

    @Test
    fun aPartBelowTheLimitsShowsNoLimit() {
        val facts = fixtureFacts()
        show(facts, VideoDocument(VideoCuts(facts.duration)), EditScope.Whole)

        compose.onNodeWithText(fixtures.text(R.string.video_markup_limit_scope)).assertDoesNotExist()
        compose.onNodeWithText(fixtures.text(R.string.video_markup_limit_document)).assertDoesNotExist()
    }

    private fun fixtureFacts(): SourceFacts = runBlocking { fixtures.services.sources.read(fixtures.video()).facts }

    private fun VideoDocument.filled(scope: EditScope): VideoDocument =
        (1..MarkupModule.MAX_PER_SCOPE).fold(this) { document, _ ->
            (MarkupModule.add(document, scope, dot) as MarkupAddition.Added).document
        }

    private fun show(facts: SourceFacts, document: VideoDocument, scope: EditScope) {
        val host = FixedToolHost(facts, registry, document, scope, OutputPreset.Original)
        val state = MarkupToolState()
        compose.setContent {
            AppTheme(dark = true) {
                Column {
                    MarkupActionStrip(host, state)
                    MarkupStyleControls(host, state)
                }
            }
        }
    }
}
