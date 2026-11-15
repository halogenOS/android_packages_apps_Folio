// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.settings

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.halogenos.apps.folio.core.library.GridDensity

class SettingsStore(private val preferences: SharedPreferences) {
    private val mutableAppearance = MutableStateFlow(readAppearance())
    private val mutableViewer = MutableStateFlow(readViewer())
    val appearance: StateFlow<Appearance> = mutableAppearance.asStateFlow()
    val viewer: StateFlow<ViewerSettings> = mutableViewer.asStateFlow()

    val accessRequested: Boolean get() = preferences.getBoolean(Key.ACCESS_REQUESTED.name, false)

    val notificationsRequested: Boolean get() = preferences.getBoolean(Key.NOTIFICATIONS_REQUESTED.name, false)

    fun update(value: Appearance) {
        mutableAppearance.value = value
        preferences.edit()
            .putString(Key.THEME.name, value.theme.name)
            .putString(Key.DENSITY.name, value.density.name)
            .apply()
    }

    fun update(value: ViewerSettings) {
        mutableViewer.value = value
        preferences.edit()
            .putBoolean(Key.EDGE_NAVIGATION.name, value.edgeNavigation)
            .putBoolean(Key.REMEMBER_POSITION.name, value.rememberPosition)
            .putBoolean(Key.SKIP_CONTROLS.name, value.skipControls)
            .putString(Key.SKIP_INTERVAL.name, value.skipInterval.name)
            .apply()
    }

    fun markAccessRequested() {
        preferences.edit().putBoolean(Key.ACCESS_REQUESTED.name, true).apply()
    }

    fun markNotificationsRequested() {
        preferences.edit().putBoolean(Key.NOTIFICATIONS_REQUESTED.name, true).apply()
    }

    private fun readAppearance() = Appearance().let { default ->
        Appearance(
            theme = choice<ThemeMode>(Key.THEME) ?: default.theme,
            density = choice<GridDensity>(Key.DENSITY) ?: default.density,
        )
    }

    private fun readViewer() = ViewerSettings().let { default ->
        ViewerSettings(
            edgeNavigation = preferences.getBoolean(Key.EDGE_NAVIGATION.name, default.edgeNavigation),
            rememberPosition = preferences.getBoolean(Key.REMEMBER_POSITION.name, default.rememberPosition),
            skipControls = preferences.getBoolean(Key.SKIP_CONTROLS.name, default.skipControls),
            skipInterval = choice<SkipInterval>(Key.SKIP_INTERVAL) ?: default.skipInterval,
        )
    }

    private inline fun <reified T : Enum<T>> choice(key: Key): T? =
        preferences.getString(key.name, null)?.let { stored -> enumValues<T>().firstOrNull { it.name == stored } }

    private enum class Key {
        THEME,
        DENSITY,
        EDGE_NAVIGATION,
        REMEMBER_POSITION,
        SKIP_CONTROLS,
        SKIP_INTERVAL,
        ACCESS_REQUESTED,
        NOTIFICATIONS_REQUESTED,
    }
}
