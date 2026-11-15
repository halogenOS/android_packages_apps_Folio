// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio

import android.app.Notification
import android.text.format.Formatter
import org.halogenos.apps.folio.core.bytes.mebibytes
import org.halogenos.apps.folio.core.failure.FailureClass
import org.halogenos.apps.folio.core.media.MimeType
import org.halogenos.apps.folio.engine.export.plan.ExportFailureReason
import org.halogenos.apps.folio.engine.export.plan.RenderedKind
import org.halogenos.apps.folio.engine.export.plan.SaveKind
import org.halogenos.apps.folio.engine.export.progress.ExportProgress
import org.halogenos.apps.folio.engine.export.progress.ExportStage
import org.halogenos.apps.folio.engine.export.registry.ExportId
import org.halogenos.apps.folio.engine.export.registry.ExportIdentity
import org.halogenos.apps.folio.engine.export.registry.ExportSource
import org.halogenos.apps.folio.engine.export.run.SavedMedia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.halogenos.apps.folio.videoeditor.R as VideoEditorR

class ExportNotificationsTest {
    private val notifications = ExportNotifications(application, ExportDeepLinks(application))
    private val encoderFailure = ExportFailureReason.Classified(FailureClass.ENCODER)
    private val export = ExportIdentity(
        ExportId.random(),
        ExportSource("content://media/external/video/media/1"),
        SaveKind.Rendered(RenderedKind.VIDEO),
    )

    @Test
    fun progressIsOngoingWithItsPercentStageAndStopAction() {
        val progress = ExportProgress.STARTING.copy(stage = ExportStage.VIDEO, shown = 0.4f)

        val notification = notifications.build(ExportNotice.Progress(export, progress))

        assertNotEquals(0, notification.flags and Notification.FLAG_ONGOING_EVENT)
        assertEquals(40, notification.extras.getInt(Notification.EXTRA_PROGRESS))
        assertEquals(
            application.getString(R.string.export_progress, 40, text(VideoEditorR.string.export_stage_video)),
            notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString(),
        )
        assertEquals(text(VideoEditorR.string.export_stop), notification.actions.single().title.toString())
    }

    @Test
    fun theLockScreenSeesOnlyTheTitle() {
        val notification = notifications.build(ExportNotice.Failed(export, encoderFailure))

        assertEquals(Notification.VISIBILITY_PRIVATE, notification.visibility)
        val public = notification.publicVersion
        assertEquals(
            text(VideoEditorR.string.export_title_not_saved_video),
            public.extras.getString(Notification.EXTRA_TITLE),
        )
        assertNull(public.extras.getCharSequence(Notification.EXTRA_TEXT))
    }

    @Test
    fun aFailureShowsItsMessageAndClosesOnTap() {
        val notification = notifications.build(ExportNotice.Failed(export, encoderFailure))

        assertEquals(
            text(VideoEditorR.string.export_failed_encoder),
            notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString(),
        )
        assertNotEquals(0, notification.flags and Notification.FLAG_AUTO_CANCEL)
        assertEquals(0, notification.flags and Notification.FLAG_ONGOING_EVENT)
    }

    @Test
    fun aStorageShortageNamesTheMissingSpace() {
        val shortage = ExportFailureReason.StorageShortage(required = 64.mebibytes)

        val notification = notifications.build(ExportNotice.Failed(export, shortage))

        assertEquals(
            application.getString(
                VideoEditorR.string.export_failed_storage_shortage,
                Formatter.formatShortFileSize(application, shortage.required.bytes),
            ),
            notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString(),
        )
    }

    @Test
    fun savedAudioIsTitledAsAudioAndOpensTheCopy() {
        val media = SavedMedia("content://media/external/audio/media/7", MimeType("audio/mp4"))

        val notification = notifications.build(ExportNotice.Saved(SaveKind.Rendered(RenderedKind.AUDIO), media))

        val title = notification.extras.getString(Notification.EXTRA_TITLE)
        assertEquals(text(VideoEditorR.string.export_title_saved_audio), title)
        assertNotNull(notification.contentIntent)
    }
}
