// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.save

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

internal class ExportStart(
    private val permission: ExportNotificationPermission,
    private val startOffered: () -> Unit,
    private val ask: () -> Unit,
) {
    val asksForNotifications: Boolean get() = permission.required

    fun start() = if (permission.required) ask() else startOffered()
}

@Composable
internal fun rememberExportStart(permission: ExportNotificationPermission, startOffered: () -> Unit): ExportStart {
    val startOfferedSave by rememberUpdatedState(startOffered)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        startOfferedSave()
    }
    return remember(permission, launcher) {
        ExportStart(permission, startOffered = { startOfferedSave() }) {
            permission.markAsked()
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
