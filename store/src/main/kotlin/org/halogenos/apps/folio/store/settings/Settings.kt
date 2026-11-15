// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.settings

import org.halogenos.apps.folio.core.library.GridDensity
import org.halogenos.apps.folio.core.video.MediaDuration

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    ;

    fun isDark(systemDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemDark
        LIGHT -> false
        DARK -> true
    }
}

data class Appearance(val theme: ThemeMode = ThemeMode.SYSTEM, val density: GridDensity = GridDensity.MEDIUM)

enum class SkipInterval(val seconds: Int) {
    FIVE_SECONDS(5),
    TEN_SECONDS(10),
    FIFTEEN_SECONDS(15),
    THIRTY_SECONDS(30),
    SIXTY_SECONDS(60),
    ;

    val length: MediaDuration get() = MediaDuration.ofSeconds(seconds.toLong())
}

data class ViewerSettings(
    val edgeNavigation: Boolean = true,
    val rememberPosition: Boolean = true,
    val skipControls: Boolean = true,
    val skipInterval: SkipInterval = SkipInterval.TEN_SECONDS,
)
