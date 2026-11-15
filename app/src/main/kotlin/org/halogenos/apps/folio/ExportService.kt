// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.launch
import org.halogenos.apps.folio.engine.export.power.ExportWakeLock
import org.halogenos.apps.folio.engine.export.power.WakeLockRenewal
import org.halogenos.apps.folio.engine.export.progress.ExportProgress
import org.halogenos.apps.folio.engine.export.registry.ExportHandle
import org.halogenos.apps.folio.engine.export.registry.ExportId
import org.halogenos.apps.folio.engine.export.registry.ExportIdentity
import org.halogenos.apps.folio.engine.export.registry.ExportStatus
import org.halogenos.apps.folio.engine.export.registry.RunningExports
import org.halogenos.apps.folio.engine.export.run.ExportStop

private const val ACTION_WATCH = "org.halogenos.apps.folio.WATCH_EXPORT"
private const val ACTION_STOP = "org.halogenos.apps.folio.STOP_EXPORT"
private const val EXTRA_EXPORT = "export"
private val PROGRESS_INTERVAL = 1.seconds

class ExportService : Service() {
    private val exports: RunningExports by lazy { appServices.exports }
    private val wakeLock: ExportWakeLock by lazy { appServices.exportWakeLock }
    private val links by lazy { appServices.exportLinks }
    private val scope = MainScope()
    private val notifications by lazy { ExportNotifications(this, links) }
    private val watched = mutableMapOf<ExportId, Job>()
    private var lastStartId = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        checkMainThread()
        lastStartId = startId
        val export = intent?.getStringExtra(EXTRA_EXPORT)?.let(ExportIdentity::ofText)
        when (intent?.action) {
            ACTION_WATCH -> checkNotNull(export) { "A watch names its export" }.let { watched ->
                startForeground(
                    EXPORT_NOTIFICATION_ID,
                    notifications.build(ExportNotice.Progress(watched, ExportProgress.STARTING)),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING,
                )
                exports.find(watched.id)?.let(::watch)
            }
            ACTION_STOP -> export?.let { exports.find(it.id) }?.stop(ExportStop.DISCARDED)
        }
        settle()
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        checkMainThread()
        watched.keys.mapNotNull(exports::find).forEach { it.stop(ExportStop.TIME_LIMIT) }
        watched.values.forEach(Job::cancel)
        watched.clear()
        lastStartId = startId
        settle()
    }

    override fun onDestroy() {
        scope.cancel()
        wakeLock.release()
        super.onDestroy()
    }

    @OptIn(FlowPreview::class)
    private fun watch(handle: ExportHandle) {
        val export = handle.identity
        if (export.id in watched) return
        watched[export.id] = scope.launch {
            val renewal = WakeLockRenewal(wakeLock) { SystemClock.elapsedRealtime().milliseconds }
            val progress = launch {
                handle.status.filterIsInstance<ExportStatus.Running>().sample(PROGRESS_INTERVAL).collect {
                    notifications.show(ExportNotice.Progress(export, it.progress))
                    renewal.update(it.progress.work)
                }
            }
            handle.status.first { it is ExportStatus.Finished }
            progress.cancel()
            watched -= export.id
            settle()
        }
    }

    private fun settle() {
        if (watched.isNotEmpty()) return
        stopForeground(STOP_FOREGROUND_REMOVE)
        wakeLock.release()
        stopSelf(lastStartId)
    }

    private fun checkMainThread() =
        check(Looper.myLooper() == Looper.getMainLooper()) { "The service runs on the main thread" }

    companion object {
        fun watch(context: Context, export: ExportIdentity) {
            context.startForegroundService(intent(context, ACTION_WATCH, export))
        }

        fun stopIntent(context: Context, export: ExportIdentity): Intent = intent(context, ACTION_STOP, export)

        private fun intent(context: Context, action: String, export: ExportIdentity) =
            Intent(context, ExportService::class.java).setAction(action).putExtra(EXTRA_EXPORT, export.toText())
    }
}
