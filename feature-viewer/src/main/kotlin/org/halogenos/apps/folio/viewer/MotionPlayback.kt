// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.io.File
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.halogenos.apps.folio.store.reads.MediaRead

@Composable
internal fun MotionPage(
    clip: MediaRead<File>?,
    name: String?,
    steps: FileSteps,
    onShowStill: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier.fillMaxSize().semantics { name?.let { contentDescription = it } },
        contentAlignment = Alignment.Center,
    ) {
        when (clip) {
            null -> PhotoLoadingIndicator()
            is MediaRead.Read -> MotionPlayback(clip.value, onShowStill)
            is MediaRead.Failure -> FileUnavailable(clip, steps)
        }
    }
}

@Composable
private fun MotionPlayback(clip: File, onShowStill: () -> Unit) {
    val loop = remember(clip) { LoopingClip(clip) }
    val state by loop.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(loop) {
        loop.play(true)
        onPauseOrDispose { loop.play(false) }
    }
    when (val shown = state) {
        ClipState.Preparing -> PhotoLoadingIndicator()
        is ClipState.Playing -> AndroidView(
            factory = { context -> TextureView(context).apply { surfaceTextureListener = loop } },
            modifier = Modifier.aspectRatio(shown.frame.width.toFloat() / shown.frame.height),
        )
        is ClipState.Failed -> FailureOverlay(R.string.motion_failed, FailureStep(R.string.view_still, onShowStill))
    }
}

private sealed interface ClipState {
    data object Preparing : ClipState

    data class Playing(val frame: IntSize) : ClipState

    data class Failed(val cause: IOException) : ClipState
}

private class LoopingClip(private val clip: File) : RememberObserver, TextureView.SurfaceTextureListener {
    private val player = MediaPlayer()
    private val mutableState = MutableStateFlow<ClipState>(ClipState.Preparing)
    private var surface: Surface? = null
    private var playing = false

    val state: StateFlow<ClipState> = mutableState.asStateFlow()

    override fun onRemembered() {
        player.setOnPreparedListener {
            mutableState.value = ClipState.Playing(IntSize(it.videoWidth, it.videoHeight))
            play(playing)
        }
        player.setOnErrorListener { _, what, extra ->
            mutableState.value = ClipState.Failed(IOException("The player stopped with error $what ($extra)"))
            true
        }
        player.isLooping = true
        player.setVolume(0f, 0f)
        try {
            player.setDataSource(clip.path)
            player.prepareAsync()
        } catch (exception: IOException) {
            mutableState.value = ClipState.Failed(exception)
        }
    }

    override fun onForgotten() = release()

    override fun onAbandoned() = release()

    fun play(wanted: Boolean) {
        playing = wanted
        if (state.value !is ClipState.Playing) return
        if (wanted) player.start() else player.pause()
    }

    private fun release() {
        player.release()
        surface?.release()
        surface = null
    }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
        surface = Surface(texture).also(player::setSurface)
    }

    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = Unit

    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        surface?.release()
        surface = null
        return true
    }

    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
}
