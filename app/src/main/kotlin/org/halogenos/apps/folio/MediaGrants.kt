// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import org.halogenos.apps.folio.core.library.MediaPermissions
import org.halogenos.apps.folio.store.settings.SettingsStore

private val mediaReadPermissions = listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)

internal val requestedPermissions = mediaReadPermissions + listOf(
    Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
    Manifest.permission.ACCESS_MEDIA_LOCATION,
)

internal fun Activity.readMediaPermissions(settings: SettingsStore) = MediaPermissions(
    images = isGranted(Manifest.permission.READ_MEDIA_IMAGES),
    videos = isGranted(Manifest.permission.READ_MEDIA_VIDEO),
    userSelected = isGranted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED),
    requestedBefore = settings.accessRequested,
    refusedWithoutPrompt = mediaReadPermissions.any { !isGranted(it) && !shouldShowRequestPermissionRationale(it) },
)

private fun Activity.isGranted(permission: String) =
    checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
