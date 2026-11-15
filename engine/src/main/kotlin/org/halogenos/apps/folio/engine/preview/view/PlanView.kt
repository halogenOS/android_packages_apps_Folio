// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.view

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.view.Surface
import android.view.TextureView
import android.widget.FrameLayout
import kotlin.coroutines.resume
import kotlin.math.roundToLong
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit
import kotlinx.coroutines.suspendCancellableCoroutine
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.time.MonotonicTime
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.engine.preview.playback.FrameWait
import org.halogenos.apps.folio.engine.preview.thread.checkMainThread

internal class PlanView(context: Context) : FrameLayout(context) {
    private var attached: TextureSurface? = null

    val surface: Surface? get() = attached?.surface

    var frameSize: PixelSize? = null
        set(value) {
            checkMainThread()
            field = value
            value?.let { attached?.texture?.setDefaultBufferSize(it.width, it.height) }
            fit()
        }

    var onChanged: () -> Unit = {}

    var onLost: (TextureSurface) -> Unit = TextureSurface::release

    var onShown: (TextureView) -> Unit = {}

    private val frames = AwaitedFrames(this)
    private var showsFrame = false

    private val output = TextureView(context).also {
        it.isOpaque = false
        it.surfaceTextureListener = Listener()
        addView(it)
    }

    val size: PixelSize? get() = if (width > 0 && height > 0) PixelSize(width, height) else null

    val displayFrame: MediaDuration
        get() {
            val frame = 1.seconds / checkNotNull(display).refreshRate.toDouble()
            return MediaDuration(frame.toDouble(DurationUnit.MICROSECONDS).roundToLong())
        }

    suspend fun awaitFrame(
        marker: MonotonicTime,
        current: () -> Boolean,
        superseded: suspend () -> Unit,
        changed: suspend () -> Unit,
        awaitCommit: Boolean,
    ): FrameWait {
        checkMainThread()
        val frame = frames.offer(marker, current, awaitCommit)
        frames.showIfLatched(attached?.texture?.timestamp) { onShown(output) }
        try {
            return frame.awaitShown(superseded, changed)
        } finally {
            frames.withdraw(frame)
        }
    }

    suspend fun awaitDisplayFrame() = suspendCancellableCoroutine { continuation ->
        val callback = Runnable { if (continuation.isActive) continuation.resume(Unit) }
        postOnAnimation(callback)
        continuation.invokeOnCancellation { removeCallbacks(callback) }
    }

    fun readShownFrame(): Bitmap? {
        checkMainThread()
        val size = frameSize?.takeIf { showsFrame && output.isAvailable } ?: return null
        return output.getBitmap(size.width, size.height)
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        fit()
    }

    private fun fit() {
        val buffer = frameSize ?: return
        if (output.width == 0 || output.height == 0) return
        val scale = minOf(output.width.toFloat() / buffer.width, output.height.toFloat() / buffer.height)
        val centreX = output.width / 2f
        val centreY = output.height / 2f
        output.setTransform(
            Matrix().apply {
                setScale(buffer.width * scale / output.width, buffer.height * scale / output.height, centreX, centreY)
            },
        )
    }

    private inner class Listener : TextureView.SurfaceTextureListener {
        override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
            frameSize?.let { texture.setDefaultBufferSize(it.width, it.height) }
            attached = TextureSurface(Surface(texture), texture)
            showsFrame = false
            fit()
            onChanged()
        }

        override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) {
            fit()
            onChanged()
        }

        override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
            val lost = attached
            attached = null
            showsFrame = false
            lost?.let(onLost)
            return false
        }

        override fun onSurfaceTextureUpdated(texture: SurfaceTexture) {
            showsFrame = true
            frames.showAfterUpdate(texture.timestamp) { onShown(output) }
        }
    }
}
