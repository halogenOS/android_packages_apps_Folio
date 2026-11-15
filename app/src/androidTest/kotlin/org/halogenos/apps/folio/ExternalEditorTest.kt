// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleCallback
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import androidx.test.uiautomator.UiDevice
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.editortest.CLIENT_PACKAGE
import org.halogenos.apps.folio.editortest.EditReceipt
import org.halogenos.apps.folio.editortest.EditRequestMode
import org.halogenos.apps.folio.editortest.MODE_EXTRA
import org.halogenos.apps.folio.editortest.OutputFixture
import org.halogenos.apps.folio.editortest.PIPE_WRITE_STARTED_ACTION
import org.halogenos.apps.folio.editortest.RECEIPT_ACTION
import org.halogenos.apps.folio.editortest.RECEIPT_EXTRA
import org.halogenos.apps.folio.editortest.RELEASE_FILE
import org.halogenos.apps.folio.editortest.REQUEST_ACTIVITY
import org.halogenos.apps.folio.photoeditor.EditorPhase
import org.halogenos.apps.folio.photoeditor.EditorSession
import org.halogenos.apps.folio.photoeditor.PhotoEdit
import org.halogenos.apps.folio.photoeditor.save.PhotoEncoding
import org.halogenos.apps.folio.photoeditor.save.SaveState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.halogenos.apps.folio.photoeditor.R as EditorR
import org.halogenos.apps.folio.ui.R as UiR

private const val OPAQUE = 255
private const val LARGE_FONT = "1.8"

class ExternalEditorTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val resumedEditors = Channel<EditorActivity>(Channel.UNLIMITED)
    private val editorLifecycle = ActivityLifecycleCallback { activity, stage ->
        if (activity is EditorActivity && stage == Stage.RESUMED) resumedEditors.trySend(activity)
    }

    @Before
    fun watchEditors() = ActivityLifecycleMonitorRegistry.getInstance().addLifecycleCallback(editorLifecycle)

    @After
    fun stopWatchingEditors() = ActivityLifecycleMonitorRegistry.getInstance().removeLifecycleCallback(editorLifecycle)

    @Test
    fun aReadGrantOpensThePhotoAndReturnsAnEditedLibraryCopy() {
        val receipt = requestReceipt(EditRequestMode.JPEG)
        brighten(awaitEditing())
        described(EditorR.string.editor_save_copy).performClick()
        val returned = receipt.awaited()
        assertEquals(Activity.RESULT_OK, returned.result)
        assertTrue(returned.sourceUnchanged)
        val photo = requireNotNull(returned.photo)
        assertEquals(PhotoEncoding.JPEG.type.value, photo.type)
        assertTrue(photo.width > 0 && photo.height > 0)
        application.contentResolver.delete(Uri.parse(photo.uri), null, null)
    }

    @Test
    fun aRequestedOutputReceivesAPngWithItsTransparentCorners() {
        val receipt = requestReceipt(EditRequestMode.OUTPUT)
        brighten(awaitEditing())
        described(EditorR.string.editor_save_output).performClick()
        val returned = receipt.awaited()
        assertEquals(Activity.RESULT_OK, returned.result)
        assertTrue(returned.sourceUnchanged)
        val photo = requireNotNull(returned.photo)
        assertTrue(photo.uri.endsWith(OutputFixture.PNG.fileName))
        assertEquals(PhotoEncoding.PNG.type.value, photo.type)
        assertEquals(640, photo.width)
        assertEquals(480, photo.height)
        assertEquals(0, photo.cornerAlpha)
    }

    @Test
    fun anOutputNamingTheSourceIsRefusedAndClosingKeepsTheSource() {
        val receipt = requestReceipt(EditRequestMode.SOURCE_ALIAS)
        val edit = awaitEditing()
        brighten(edit)
        described(EditorR.string.editor_save_output).performClick()
        awaitSaveFailure(edit, EditorR.string.editor_save_output_is_source)
        closeAndDiscard()
        val returned = receipt.awaited()
        assertEquals(Activity.RESULT_CANCELED, returned.result)
        assertTrue(returned.sourceUnchanged)
    }

    @Test
    fun unreadableImagesAndUneditedClosesReturnCancelled() {
        val refused = requestReceipt(EditRequestMode.INVALID)
        val session = session(resumedEditor())
        runBlocking { session.phase.first { it is EditorPhase.Unopenable } }
        compose.onNodeWithText(text(EditorR.string.editor_open_unreadable)).assertIsDisplayed()
        compose.onNodeWithText(text(UiR.string.close)).performClick()
        assertEquals(Activity.RESULT_CANCELED, refused.awaited().result)
        val closed = requestReceipt(EditRequestMode.PNG)
        awaitEditing()
        described(UiR.string.close).performClick()
        val returned = closed.awaited()
        assertEquals(Activity.RESULT_CANCELED, returned.result)
        assertTrue(returned.sourceUnchanged)
    }

    @Test
    fun theOutputTypeDecidesTheWrittenEncoding() {
        mapOf(
            EditRequestMode.OUTPUT_JPEG to PhotoEncoding.JPEG,
            EditRequestMode.OUTPUT_WEBP to PhotoEncoding.WEBP,
            EditRequestMode.OUTPUT_UNKNOWN to PhotoEncoding.PNG,
            EditRequestMode.PIPE to PhotoEncoding.PNG,
            EditRequestMode.OUTPUT_TYPED_BY_CONTENT to PhotoEncoding.PNG,
        ).forEach { (mode, encoding) ->
            val receipt = requestReceipt(mode)
            brighten(awaitEditing())
            described(EditorR.string.editor_save_output).performClick()
            val returned = receipt.awaited()
            assertEquals(Activity.RESULT_OK, returned.result)
            assertTrue(returned.sourceUnchanged)
            val photo = requireNotNull(returned.photo)
            assertEquals(encoding.type.value, photo.resultType)
            assertEquals(encoding.type.value, photo.decodedType)
            assertEquals(if (encoding.alpha) 0 else OPAQUE, photo.cornerAlpha)
        }
        val receipt = requestReceipt(EditRequestMode.OUTPUT_UNSUPPORTED)
        val edit = awaitEditing()
        brighten(edit)
        described(EditorR.string.editor_save_output).performClick()
        awaitSaveFailure(edit, EditorR.string.editor_save_unsupported_output)
        closeAndDiscard()
        assertTrue(receipt.awaited().sourceUnchanged)
    }

    @Test
    fun aSaveIntoAHeldPipeFinishesAcrossRotation() {
        try {
            val receipt = requestReceipt(EditRequestMode.HELD_PIPE)
            brighten(awaitEditing())
            val committing = broadcast(PIPE_WRITE_STARTED_ACTION)
            described(EditorR.string.editor_save_output).performClick()
            runBlocking { committing.join() }
            device.setOrientationLeft()
            awaitLandscapeEditor()
            shell("run-as $CLIENT_PACKAGE touch files/$RELEASE_FILE")
            val returned = receipt.awaited()
            assertEquals(Activity.RESULT_OK, returned.result)
            assertEquals(PhotoEncoding.JPEG.type.value, requireNotNull(returned.photo).decodedType)
            assertTrue(returned.sourceUnchanged)
        } finally {
            device.setOrientationNatural()
            device.unfreezeRotation()
        }
    }

    @Test
    fun landscapeWithLargeTextKeepsEverySectionAndSaveReachable() {
        val fontScale = shell("settings get system font_scale").trim()
        try {
            shell("settings put system font_scale $LARGE_FONT")
            val receipt = requestReceipt(EditRequestMode.PNG)
            awaitEditing()
            device.setOrientationLeft()
            brighten(awaitLandscapeEditor())
            listOf(
                EditorR.string.editor_adjust,
                EditorR.string.editor_filters,
                EditorR.string.editor_crop,
                EditorR.string.editor_markup,
            ).forEach { section ->
                compose.onNode(hasText(text(section)) and hasClickAction()).assertIsDisplayed().performClick()
                described(EditorR.string.editor_save_copy).assertIsDisplayed()
            }
            described(EditorR.string.editor_save_copy).performClick()
            val returned = receipt.awaited()
            assertEquals(Activity.RESULT_OK, returned.result)
            assertTrue(returned.sourceUnchanged)
            val photo = requireNotNull(returned.photo)
            assertEquals(PhotoEncoding.PNG.type.value, photo.type)
            application.contentResolver.delete(Uri.parse(photo.uri), null, null)
        } finally {
            shell("settings put system font_scale $fontScale")
            device.setOrientationNatural()
            device.unfreezeRotation()
        }
    }

    private fun requestReceipt(mode: EditRequestMode): Deferred<Intent> {
        val receipt = broadcast(RECEIPT_ACTION)
        shell("am force-stop $CLIENT_PACKAGE")
        shell("am start -W -n $CLIENT_PACKAGE/$REQUEST_ACTIVITY --es $MODE_EXTRA ${mode.name}")
        return receipt
    }

    private fun broadcast(action: String): Deferred<Intent> {
        val received = CompletableDeferred<Intent>()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                received.complete(intent)
            }
        }
        application.registerReceiver(receiver, IntentFilter(action), Context.RECEIVER_EXPORTED)
        received.invokeOnCompletion { application.unregisterReceiver(receiver) }
        return received
    }

    private fun Deferred<Intent>.awaited(): EditReceipt =
        EditReceipt.decode(requireNotNull(runBlocking { await() }.getStringExtra(RECEIPT_EXTRA)))

    private fun resumedEditor(): EditorActivity = runBlocking { resumedEditors.receive() }

    private fun session(editor: EditorActivity): EditorSession =
        runBlocking(Dispatchers.Main) { ViewModelProvider(editor)[EditorSession::class.java] }

    private fun awaitEditing(editor: EditorActivity = resumedEditor()): PhotoEdit {
        val edit = runBlocking { session(editor).phase.filterIsInstance<EditorPhase.Editing>().first().edit }
        described(UiR.string.editor_brightness).assertIsEnabled()
        return edit
    }

    private fun awaitLandscapeEditor(): PhotoEdit {
        val editor = resumedEditor()
        assertEquals(Configuration.ORIENTATION_LANDSCAPE, editor.resources.configuration.orientation)
        return awaitEditing(editor)
    }

    private fun awaitSaveFailure(edit: PhotoEdit, @StringRes message: Int) {
        runBlocking { edit.saveState.first { it is SaveState.Failed } }
        compose.onNodeWithText(text(message)).assertIsDisplayed()
    }

    private fun brighten(edit: PhotoEdit) {
        described(UiR.string.editor_brightness).performSemanticsAction(SemanticsActions.SetProgress) {
            assertTrue(it(10f))
        }
        runBlocking { edit.history.first { it.current.changed } }
    }

    private fun closeAndDiscard() {
        described(UiR.string.close).performClick()
        compose.onNodeWithText(text(EditorR.string.editor_discard)).performClick()
    }

    private fun described(@StringRes label: Int): SemanticsNodeInteraction =
        compose.onNodeWithContentDescription(text(label))

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
            .bufferedReader()
            .use { it.readText() }
}
