// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.inspection

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.widget.FrameLayout
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import org.halogenos.apps.folio.core.media.PixelSize

internal class AwaitedFrame(val marker: Long, private val current: () -> Boolean) {
    private val done = CompletableDeferred<Unit>()

    val shown: Deferred<Unit> get() = done

    fun latchedIn(timestamp: Long?): Boolean = timestamp == marker && current()

    fun markShown() {
        check(done.complete(Unit)) { "A frame is shown once" }
    }
}

class FrameOutputs internal constructor(context: Context) : FrameLayout(context) {
    private inner class Slot : TextureView.SurfaceTextureListener {
        val view = TextureView(context).also {
            it.isOpaque = false
            it.surfaceTextureListener = this
        }
        var surface: Surface? = null
        var texture: SurfaceTexture? = null

        override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
            this.texture = texture
            surface = Surface(texture)
            view.fit(videoSize)
            if (shown.surface != null && hidden.surface != null) onReady()
        }

        override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = view.fit(videoSize)

        override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
            val output = surface
            surface = null
            this.texture = null
            val release = {
                output?.release()
                texture.release()
            }
            val cleanup = onLost()
            if (cleanup == null) release() else cleanup.invokeOnCompletion { release() }
            return false
        }

        override fun onSurfaceTextureUpdated(texture: SurfaceTexture) {
            if (this === hidden) postInvalidateOnAnimation()
        }
    }

    private var shown = Slot()
    private var hidden = Slot()
    private var awaited: AwaitedFrame? = null

    internal var onReady: () -> Unit = {}

    internal var onLost: () -> Job? = { null }

    var videoSize: PixelSize? = null
        set(value) {
            field = value
            shown.view.fit(value)
            hidden.view.fit(value)
        }

    internal val front: Surface? get() = shown.surface

    internal val back: Surface? get() = hidden.surface

    fun readShownFrame(size: PixelSize): Bitmap? =
        shown.view.takeIf { it.isAvailable }?.getBitmap(size.width, size.height)

    init {
        addView(shown.view)
        addView(hidden.view)
        applyRoles()
    }

    internal fun offer(marker: Long, current: () -> Boolean): AwaitedFrame =
        AwaitedFrame(marker, current).also {
            awaited = it
            invalidate()
        }

    internal fun withdraw(frame: AwaitedFrame) {
        if (awaited === frame) awaited = null
    }

    override fun onRequestSendAccessibilityEvent(child: View, event: AccessibilityEvent): Boolean =
        event.eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
            super.onRequestSendAccessibilityEvent(child, event)

    override fun dispatchDraw(canvas: Canvas) {
        val frame = awaited?.takeIf { it.latchedIn(hidden.texture?.timestamp) }
        if (frame != null) {
            awaited = null
            shown = hidden.also { hidden = shown }
            applyRoles()
            viewTreeObserver.registerFrameCommitCallback(frame::markShown)
            postInvalidateOnAnimation()
        }
        super.dispatchDraw(canvas)
    }

    private fun applyRoles() {
        shown.view.alpha = 1f
        hidden.view.alpha = 0f
    }

    internal companion object {
        const val COUNT = 2
    }
}

private fun TextureView.fit(video: PixelSize?) {
    if (video == null || width == 0 || height == 0) return
    val scale = minOf(width.toFloat() / video.width, height.toFloat() / video.height)
    val fitted = Matrix()
    fitted.setScale(video.width * scale / width, video.height * scale / height, width / 2f, height / 2f)
    setTransform(fitted)
}
