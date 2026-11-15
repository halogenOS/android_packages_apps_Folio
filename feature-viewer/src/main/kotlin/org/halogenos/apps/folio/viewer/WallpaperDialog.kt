// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.launch
import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.store.wallpapers.WallpaperResult
import org.halogenos.apps.folio.store.wallpapers.WallpaperScreens
import org.halogenos.apps.folio.ui.R as UiR

@Composable
internal fun WallpaperDialog(
    file: MediaFile,
    wallpapers: WallpaperSetter,
    onDismiss: () -> Unit,
    onResult: (WallpaperResult) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val crop = remember(file) { wallpapers.cropIntent(file) }
    var applying by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!applying) onDismiss() },
        title = { Text(stringResource(R.string.wallpaper)) },
        text = {
            Column {
                if (applying) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                WallpaperScreens.entries.forEach { screens ->
                    DialogChoice(screens.label, enabled = !applying) {
                        applying = true
                        scope.launch {
                            onResult(wallpapers.apply(file, screens))
                            onDismiss()
                        }
                    }
                }
                crop?.let { intent ->
                    DialogChoice(R.string.wallpaper_crop, enabled = !applying) {
                        context.startActivity(intent)
                        onDismiss()
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !applying) { Text(stringResource(UiR.string.cancel)) }
        },
    )
}

@get:StringRes
internal val WallpaperResult.message: Int
    get() = when (this) {
        WallpaperResult.Applied -> R.string.wallpaper_done
        is WallpaperResult.Unreadable -> failure.message
        WallpaperResult.Refused, is WallpaperResult.Failed -> R.string.wallpaper_failed
    }

@get:StringRes
private val WallpaperScreens.label: Int
    get() = when (this) {
        WallpaperScreens.HOME -> R.string.wallpaper_home
        WallpaperScreens.LOCK -> R.string.wallpaper_lock
        WallpaperScreens.BOTH -> R.string.wallpaper_both
    }

@Composable
private fun DialogChoice(@StringRes label: Int, enabled: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth()) { Text(stringResource(label)) }
}
