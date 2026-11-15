// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import org.halogenos.apps.folio.engine.export.registry.ExportIdentity
import org.halogenos.apps.folio.videoeditor.R as VideoEditorR
import org.halogenos.apps.folio.videoeditor.export.label
import org.halogenos.apps.folio.videoeditor.export.textOf
import org.halogenos.apps.folio.videoeditor.export.title

const val EXPORT_NOTIFICATION_ID = 22
const val EXPORT_RESULT_NOTIFICATION_ID = 23
const val EXPORT_CHANNEL_ID = "video-export"
private const val PERCENT = 100
private const val PENDING_FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

class ExportNotifications(private val context: Context, private val links: ExportDeepLinks) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    fun createChannel() {
        val channel = NotificationChannel(
            EXPORT_CHANNEL_ID,
            context.getString(R.string.export_channel),
            NotificationManager.IMPORTANCE_LOW,
        )
        channel.setSound(null, null)
        manager.createNotificationChannel(channel)
    }

    fun show(notice: ExportNotice) = manager.notify(
        if (notice is ExportNotice.Progress) EXPORT_NOTIFICATION_ID else EXPORT_RESULT_NOTIFICATION_ID,
        build(notice),
    )

    fun build(notice: ExportNotice): Notification {
        val builder = base(notice)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(base(notice).build())
            .setContentIntent(opening(notice))
        when (notice) {
            is ExportNotice.Progress -> builder
                .setCategory(Notification.CATEGORY_PROGRESS)
                .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
                .setContentText(
                    context.getString(
                        R.string.export_progress,
                        notice.progress.percent,
                        context.getString(notice.progress.label),
                    ),
                )
                .setProgress(PERCENT, notice.progress.percent, false)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .addAction(stopAction(notice.export))
            is ExportNotice.Failed -> {
                val text = context.textOf(notice.failure)
                builder.setContentText(text).setStyle(Notification.BigTextStyle().bigText(text)).finished()
            }
            is ExportNotice.Saved, is ExportNotice.Stopped -> builder.finished()
        }
        return builder.build()
    }

    private fun Notification.Builder.finished() = setCategory(Notification.CATEGORY_STATUS).setAutoCancel(true)

    private fun base(notice: ExportNotice) = Notification.Builder(context, EXPORT_CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_launcher_monochrome)
        .setContentTitle(context.getString(notice.kind.title(notice.state)))

    private fun opening(notice: ExportNotice): PendingIntent =
        PendingIntent.getActivity(context, EXPORT_NOTIFICATION_ID, target(notice), PENDING_FLAGS)

    private fun target(notice: ExportNotice): Intent = when (notice) {
        is ExportNotice.Saved -> links.viewerOf(notice.media)
        is ExportNotice.Progress -> links.editorOf(notice.export.source)
        is ExportNotice.Failed -> links.sourceOf(notice.export.source)
        is ExportNotice.Stopped -> links.sourceOf(notice.export.source)
    }

    private fun stopAction(export: ExportIdentity): Notification.Action {
        val stop = PendingIntent.getService(
            context,
            EXPORT_NOTIFICATION_ID,
            ExportService.stopIntent(context, export),
            PENDING_FLAGS,
        )
        return Notification.Action.Builder(null, context.getString(VideoEditorR.string.export_stop), stop).build()
    }
}
