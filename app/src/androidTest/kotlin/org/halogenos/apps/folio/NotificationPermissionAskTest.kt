// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import org.halogenos.apps.folio.store.settings.SettingsStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationPermissionAskTest {
    private val preferences = application.getSharedPreferences("notification-ask-test", Context.MODE_PRIVATE)
    private val settings = SettingsStore(preferences)

    @After
    fun forgetTheRequest() {
        check(preferences.edit().clear().commit())
    }

    @Test
    fun theRequestIsRememberedOnce() {
        assertFalse(settings.notificationsRequested)

        NotificationPermissionAsk(application, settings).markAsked()

        assertTrue(SettingsStore(preferences).notificationsRequested)
    }

    @Test
    fun anAskIsRequiredOnlyWhileThePermissionIsMissing() {
        val granted = application.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

        assertEquals(!granted, NotificationPermissionAsk(application, settings).required)
    }
}
