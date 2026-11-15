// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import org.halogenos.apps.folio.store.settings.SettingsStore
import org.halogenos.apps.folio.videoeditor.save.ExportNotificationPermission

class NotificationPermissionAsk(private val context: Context, private val settings: SettingsStore) :
    ExportNotificationPermission {
    override val required: Boolean
        get() = context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED && !settings.notificationsRequested

    override fun markAsked() = settings.markNotificationsRequested()
}
