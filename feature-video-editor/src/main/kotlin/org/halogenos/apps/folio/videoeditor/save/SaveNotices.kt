// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.save

import androidx.annotation.StringRes
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import org.halogenos.apps.folio.engine.export.run.SavedMedia
import org.halogenos.apps.folio.videoeditor.R

@Composable
internal fun SaveNotices(notice: SaveNotice?, snackbar: SnackbarHostState, onShown: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val shown by rememberUpdatedState(onShown)
    LaunchedEffect(notice) {
        suspend fun offerOpen(@StringRes message: Int, media: SavedMedia) {
            val action = resources.getString(R.string.video_save_open)
            val opened = snackbar.showSnackbar(resources.getString(message), action)
            if (opened == SnackbarResult.ActionPerformed && !context.open(media)) {
                snackbar.showSnackbar(resources.getString(R.string.video_saved_open_failed))
            }
        }
        when (notice) {
            null -> return@LaunchedEffect
            is SaveNotice.AudioSaved -> offerOpen(R.string.video_save_audio_saved, notice.media)
            is SaveNotice.FrameSaved -> offerOpen(R.string.video_save_frame_saved, notice.media)
            SaveNotice.FrameFailed -> snackbar.showSnackbar(resources.getString(R.string.video_save_frame_failed))
            SaveNotice.AnotherExportRunning ->
                snackbar.showSnackbar(resources.getString(R.string.video_save_refused_another_running))
        }
        shown()
    }
}
