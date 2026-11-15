// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor

import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.edit.geometry.CropAdjustment
import org.halogenos.apps.folio.edit.geometry.CropAspect
import org.halogenos.apps.folio.edit.markup.MarkupShape
import org.halogenos.apps.folio.edit.markup.ShapePoints
import org.halogenos.apps.folio.edit.tone.Adjustment
import org.halogenos.apps.folio.edit.tone.FilterStyle
import org.halogenos.apps.folio.store.drafts.ClipboardState
import org.halogenos.apps.folio.ui.R as UiR
import org.halogenos.apps.folio.ui.edit.MarkupAction
import org.halogenos.apps.folio.ui.extensions.org.halogenos.apps.folio.edit.geometry.label
import org.halogenos.apps.folio.ui.extensions.org.halogenos.apps.folio.edit.tone.label
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private const val PHOTO_COLOR = 0xff6080a0.toInt()
private const val PORTRAIT_PHOTO_SHARE = 0.55f
private const val LANDSCAPE_PHOTO_SHARE = 0.5f
private const val LARGE_FONT = 1.8f

class EditorFeaturesTest {
    @get:Rule(order = 0) val fixtures = EditorFixtures()
    @get:Rule(order = 1) val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun adjustmentsHistoryCompareFiltersCropAndClipboardAreWired() {
        val edit = showEditor()
        Adjustment.entries.forEach { adjustment ->
            choose(R.string.editor_adjustments, adjustment.label)
            described(adjustment.label).performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(20f)) }
        }
        menu(R.string.editor_reset)
        choose(R.string.editor_adjustments, UiR.string.editor_exposure)
        described(UiR.string.editor_exposure).performSemanticsAction(SemanticsActions.SetProgress) { it(15f) }
        described(R.string.editor_undo).performClick()
        described(R.string.editor_redo).assertIsEnabled().performClick()
        described(UiR.string.show_original).performTouchInput { down(center) }
        described(UiR.string.show_original).assertIsSelected()
        described(UiR.string.show_original).performTouchInput { up() }
        tab(R.string.editor_filters)
        FilterStyle.entries.forEach { choose(R.string.editor_filters, it.label) }
        described(R.string.editor_filter_strength).performSemanticsAction(SemanticsActions.SetProgress) { it(65f) }
        tab(R.string.editor_crop)
        chooseAspect(CropAspect.PORTRAIT_3_4)
        described(R.string.editor_done).performClick()
        listOf(R.string.editor_rotate, R.string.editor_flip_horizontal, R.string.editor_flip_vertical).forEach {
            described(it).performClick()
        }
        CropAdjustment.entries.forEach { adjustment ->
            choose(R.string.editor_crop_adjustments, adjustment.label)
            val shown = if (adjustment == CropAdjustment.STRAIGHTEN) 7f else 20f
            described(adjustment.label).performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(shown)) }
        }
        val copied = compose.runOnIdle { edit.history.value.current.withoutGeometry() }
        menu(R.string.editor_copy)
        runBlocking { edit.clipboardState.first { it == ClipboardState.Holding(copied) } }
        menu(R.string.editor_reset)
        menu(R.string.editor_paste)
        compose.runOnIdle { assertEquals(copied, edit.history.value.current) }
        described(R.string.editor_save_copy).assertIsEnabled()
    }

    @Test
    fun markupDrawingTextColorSelectionAndErasingWork() {
        showEditor()
        tab(R.string.editor_markup)
        val drawn = MarkupAction.GROUPS.flatten().filterIsInstance<MarkupAction.Draw>()
            .filter { it.shape.points != ShapePoints.ANCHOR }
        drawn.forEach { tool ->
            choose(R.string.editor_markup_tools, tool.label)
            described(R.string.editor_markup).performTouchInput {
                down(center - Offset(100f, 60f))
                moveTo(center + Offset(100f, 60f), delayMillis = 200)
                up()
            }
            described(R.string.editor_save_copy).assertIsEnabled()
            described(R.string.editor_undo).assertIsEnabled()
        }
        described(R.string.editor_markup_settings).performClick()
        described(UiR.string.markup_stroke_width).performSemanticsAction(SemanticsActions.SetProgress) { it(20f) }
        choose(R.string.editor_markup_settings, UiR.string.markup_opacity)
        described(UiR.string.markup_opacity).performSemanticsAction(SemanticsActions.SetProgress) { it(70f) }
        described(UiR.string.color).performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("12345x")
        compose.onNodeWithText(fixtures.text(UiR.string.apply)).assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextReplacement("007AFF")
        compose.onNodeWithText(fixtures.text(UiR.string.apply)).performClick()
        described(R.string.editor_done).performClick()
        val anchor = Offset(-120f, -100f)
        choose(R.string.editor_markup_tools, MarkupAction.Draw(MarkupShape.TEXT).label)
        described(R.string.editor_markup).performTouchInput { click(center + anchor) }
        compose.onNodeWithText(fixtures.text(UiR.string.apply)).assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("Label")
        compose.onNodeWithText(fixtures.text(UiR.string.apply)).performClick()
        choose(R.string.editor_markup_tools, MarkupAction.Select.label)
        described(R.string.editor_markup).performTouchInput {
            down(center + anchor)
            moveBy(Offset(30f, 30f))
            up()
        }
        described(R.string.editor_delete_annotation).assertIsEnabled().performClick()
        choose(R.string.editor_markup_tools, MarkupAction.Erase.label)
        described(R.string.editor_markup).performTouchInput { click(center) }
        described(R.string.editor_undo).performClick()
        described(R.string.editor_redo).assertIsEnabled().performClick()
    }

    @Test
    fun panelsLeaveThePhotoLargeAndBackClosesThemWithoutLosingChoices() {
        val name = requireNotNull(showEditor().file.name)
        val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot
        listOf(R.string.editor_adjust, R.string.editor_crop, R.string.editor_markup).forEach { section ->
            tab(section)
            val photo = compose.onNodeWithContentDescription(name).fetchSemanticsNode().boundsInRoot
            if (screen.height > screen.width) {
                assertTrue("The photo keeps most of the height", photo.height > screen.height * PORTRAIT_PHOTO_SHARE)
            } else {
                assertTrue("The photo keeps most of the width", photo.width > screen.width * LANDSCAPE_PHOTO_SHARE)
            }
            described(R.string.editor_save_copy).assertIsDisplayed()
        }
        choose(R.string.editor_markup_tools, MarkupAction.Draw(MarkupShape.REDACT).label)
        described(R.string.editor_markup_settings).performClick()
        described(R.string.editor_markup_tools).assertDoesNotExist()
        described(UiR.string.markup_stroke_width).performSemanticsAction(SemanticsActions.SetProgress) { it(20f) }
        back()
        described(R.string.editor_markup_tools).assertIsDisplayed()
        choice(MarkupAction.Draw(MarkupShape.REDACT).label).assertIsSelected()
        described(R.string.editor_markup_settings).performClick()
        val width = described(UiR.string.markup_stroke_width).fetchSemanticsNode()
            .config[SemanticsProperties.ProgressBarRangeInfo].current
        assertEquals(20f, width)
        described(R.string.editor_done).performClick()
        tab(R.string.editor_crop)
        choose(R.string.editor_crop_adjustments, CropAdjustment.HORIZONTAL.label)
        chooseAspect(CropAspect.SQUARE)
        back()
        choice(CropAdjustment.HORIZONTAL.label).assertIsDisplayed().assertIsSelected()
        described(R.string.editor_choose_aspect).performClick()
        choice(CropAspect.SQUARE.label).assertIsSelected()
        described(R.string.editor_done).performClick()
        described(UiR.string.show_original).performSemanticsAction(SemanticsActions.OnClick) { it() }
        described(R.string.editor_crop).assertDoesNotExist()
        described(UiR.string.show_original).performSemanticsAction(SemanticsActions.OnClick) { it() }
        described(R.string.editor_crop).assertExists()
    }

    @Test
    fun largeTextKeepsSaveAndPanelsReachable() {
        showEditor(fontScale = LARGE_FONT)
        tab(R.string.editor_markup)
        choose(R.string.editor_markup_tools, MarkupAction.Draw(MarkupShape.REDACT).label)
        described(R.string.editor_save_copy).assertIsDisplayed()
        described(R.string.editor_markup_settings).performClick()
        described(R.string.editor_done).assertIsDisplayed().performClick()
        described(R.string.editor_markup_tools).assertIsDisplayed()
    }

    private fun showEditor(fontScale: Float = 1f): PhotoEdit {
        val file = fixtures.photo(solid(640, 480, PHOTO_COLOR))
        val session = fixtures.session(fixtures.target(file))
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                PhotoEditor(session) {}
            }
        }
        val edit = runBlocking { session.editing() }
        described(UiR.string.editor_brightness).assertIsEnabled()
        return edit
    }

    private fun described(@StringRes label: Int): SemanticsNodeInteraction =
        compose.onNodeWithContentDescription(fixtures.text(label))

    private fun choice(@StringRes label: Int): SemanticsNodeInteraction =
        compose.onNode(hasText(fixtures.text(label)) and hasClickAction())

    private fun choose(@StringRes strip: Int, @StringRes label: Int) {
        described(strip).performScrollToNode(hasText(fixtures.text(label)) and hasClickAction())
        choice(label).performClick()
    }

    private fun chooseAspect(aspect: CropAspect) {
        described(R.string.editor_choose_aspect).performClick()
        described(R.string.editor_crop_adjustments).assertDoesNotExist()
        choose(R.string.editor_choose_aspect, aspect.label)
    }

    private fun tab(@StringRes section: Int) = choice(section).performClick()

    private fun menu(@StringRes item: Int) {
        described(R.string.editor_more).performClick()
        compose.onNodeWithText(fixtures.text(item)).performClick()
    }

    private fun back() = compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
}
