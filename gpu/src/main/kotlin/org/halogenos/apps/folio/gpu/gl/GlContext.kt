// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.gl

import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES30
import android.view.Surface
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.gpu.GlCapabilities
import org.halogenos.apps.folio.gpu.GlFailure
import org.halogenos.apps.folio.gpu.GlVersion
import org.halogenos.apps.folio.logging.warn

class GlWindow internal constructor(internal val surface: EGLSurface, val size: PixelSize)

class GlContext private constructor(
    private val display: EGLDisplay,
    private val config: EGLConfig,
    private val context: EGLContext,
    private val pbuffer: EGLSurface,
) {
    private val owner = Thread.currentThread()
    private val windows = mutableSetOf<GlWindow>()
    private var current = pbuffer

    val capabilities: GlCapabilities by lazy(LazyThreadSafetyMode.NONE) { readCapabilities() }

    fun checkThread() = check(Thread.currentThread() == owner) { "A GL object was used off the thread of its context" }

    fun window(surface: Surface): GlWindow {
        checkThread()
        val window = EGL14.eglCreateWindowSurface(display, config, surface, intArrayOf(EGL14.EGL_NONE), 0)
        if (window == EGL14.EGL_NO_SURFACE) throw eglFailure("eglCreateWindowSurface")
        val size = PixelSize(querySurface(window, EGL14.EGL_WIDTH), querySurface(window, EGL14.EGL_HEIGHT))
        return GlWindow(window, size).also { windows += it }
    }

    fun makeCurrent(window: GlWindow) {
        check(window in windows) { "The window was destroyed" }
        makeCurrent(window.surface)
    }

    fun present(window: GlWindow, timestamp: PresentationTimestamp) {
        check(window.surface == current) { "The window is not current" }
        if (!EGLExt.eglPresentationTimeANDROID(display, window.surface, timestamp.nanos)) {
            throw eglFailure("eglPresentationTimeANDROID")
        }
        if (!EGL14.eglSwapBuffers(display, window.surface)) throw eglFailure("eglSwapBuffers")
    }

    fun destroy(window: GlWindow) {
        checkThread()
        if (!windows.remove(window)) return
        if (current == window.surface) makeCurrent(pbuffer)
        cleanUp("eglDestroySurface", EGL14.eglDestroySurface(display, window.surface))
    }

    internal fun release() {
        checkThread()
        val none = EGL14.EGL_NO_SURFACE
        cleanUp("eglMakeCurrent", EGL14.eglMakeCurrent(display, none, none, EGL14.EGL_NO_CONTEXT))
        windows.forEach { cleanUp("eglDestroySurface", EGL14.eglDestroySurface(display, it.surface)) }
        windows.clear()
        cleanUp("eglDestroySurface", EGL14.eglDestroySurface(display, pbuffer))
        cleanUp("eglDestroyContext", EGL14.eglDestroyContext(display, context))
        cleanUp("eglReleaseThread", EGL14.eglReleaseThread())
        cleanUp("eglTerminate", EGL14.eglTerminate(display))
    }

    private fun makeCurrent(surface: EGLSurface) {
        if (surface == current) return
        if (!EGL14.eglMakeCurrent(display, surface, surface, context)) throw eglFailure("eglMakeCurrent")
        current = surface
    }

    private fun querySurface(surface: EGLSurface, attribute: Int): Int {
        val value = IntArray(1)
        if (!EGL14.eglQuerySurface(display, surface, attribute, value, 0)) throw eglFailure("eglQuerySurface")
        return value[0]
    }

    private fun readCapabilities(): GlCapabilities {
        checkThread()
        val glExtensions = GLES30.glGetString(GLES30.GL_EXTENSIONS).orEmpty().words()
        return GlCapabilities(
            version = GlVersion(glInteger(GLES30.GL_MAJOR_VERSION), glInteger(GLES30.GL_MINOR_VERSION)),
            eglExtensions = EGL14.eglQueryString(display, EGL14.EGL_EXTENSIONS).orEmpty().words(),
            glExtensions = glExtensions,
            maxTextureSize = glInteger(GLES30.GL_MAX_TEXTURE_SIZE),
            maxRenderbufferSize = glInteger(GLES30.GL_MAX_RENDERBUFFER_SIZE),
            halfFloatRenderable = glExtensions.any { it in HALF_FLOAT_TARGET_EXTENSIONS } &&
                rendersTo(TextureStorage.RGBA16F),
        ).also { checkGl("Reading the capabilities") }
    }

    private fun rendersTo(storage: TextureStorage): Boolean {
        val framebuffer = IntArray(1).also { GLES30.glGenFramebuffers(1, it, 0) }
        val probeSize = PixelSize(FORMAT_PROBE_SIDE, FORMAT_PROBE_SIDE)
        return GlTexture.allocate(probeSize, storage, TextureFilter.NEAREST).use { texture ->
            try {
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, framebuffer[0])
                GLES30.glFramebufferTexture2D(
                    GLES30.GL_FRAMEBUFFER,
                    GLES30.GL_COLOR_ATTACHMENT0,
                    GLES30.GL_TEXTURE_2D,
                    texture.id,
                    0,
                )
                val complete = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE
                complete && glErrors().isEmpty()
            } finally {
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
                GLES30.glDeleteFramebuffers(1, framebuffer, 0)
            }
        }
    }

    private fun eglFailure(call: String): GlFailure = eglFailure(call, EGL14.eglGetError())

    companion object {
        private val HALF_FLOAT_TARGET_EXTENSIONS = setOf("GL_EXT_color_buffer_half_float", "GL_EXT_color_buffer_float")
        private const val FORMAT_PROBE_SIDE = 16
        private const val CLIENT_VERSION = 3

        internal fun create(): GlContext {
            val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (display == EGL14.EGL_NO_DISPLAY) throw eglFailure("eglGetDisplay", EGL14.eglGetError())
            val version = IntArray(2)
            if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
                throw eglFailure("eglInitialize", EGL14.eglGetError())
            }
            try {
                val config = chooseConfig(display)
                val context = EGL14.eglCreateContext(
                    display,
                    config,
                    EGL14.EGL_NO_CONTEXT,
                    intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, CLIENT_VERSION, EGL14.EGL_NONE),
                    0,
                )
                if (context == EGL14.EGL_NO_CONTEXT) throw eglFailure("eglCreateContext", EGL14.eglGetError())
                val pbuffer = EGL14.eglCreatePbufferSurface(
                    display,
                    config,
                    intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE),
                    0,
                )
                if (pbuffer == EGL14.EGL_NO_SURFACE) {
                    val failure = eglFailure("eglCreatePbufferSurface", EGL14.eglGetError())
                    cleanUp("eglDestroyContext", EGL14.eglDestroyContext(display, context))
                    throw failure
                }
                if (!EGL14.eglMakeCurrent(display, pbuffer, pbuffer, context)) {
                    val failure = eglFailure("eglMakeCurrent", EGL14.eglGetError())
                    cleanUp("eglDestroySurface", EGL14.eglDestroySurface(display, pbuffer))
                    cleanUp("eglDestroyContext", EGL14.eglDestroyContext(display, context))
                    throw failure
                }
                return GlContext(display, config, context, pbuffer)
            } catch (failure: Throwable) {
                cleanUp("eglTerminate", EGL14.eglTerminate(display))
                throw failure
            }
        }

        private fun chooseConfig(display: EGLDisplay): EGLConfig {
            val attributes = intArrayOf(
                EGL14.EGL_RED_SIZE, CHANNEL_BITS,
                EGL14.EGL_GREEN_SIZE, CHANNEL_BITS,
                EGL14.EGL_BLUE_SIZE, CHANNEL_BITS,
                EGL14.EGL_ALPHA_SIZE, CHANNEL_BITS,
                EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT or EGL14.EGL_WINDOW_BIT,
                EGLExt.EGL_RECORDABLE_ANDROID, 1,
                EGL14.EGL_NONE,
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val count = IntArray(1)
            if (!EGL14.eglChooseConfig(display, attributes, 0, configs, 0, 1, count, 0)) {
                throw eglFailure("eglChooseConfig", EGL14.eglGetError())
            }
            return configs[0].takeIf { count[0] > 0 } ?: throw GlFailure.NoConfiguration()
        }

        private const val CHANNEL_BITS = 8

        private fun eglFailure(call: String, error: Int): GlFailure =
            if (error == EGL14.EGL_CONTEXT_LOST) GlFailure.ContextLost() else GlFailure.Egl(call, error)

        private fun cleanUp(call: String, succeeded: Boolean) {
            if (succeeded) return
            val failure = eglFailure(call, EGL14.eglGetError())
            warn("Cleanup did not complete", failure)
        }
    }
}

private fun String.words(): Set<String> = split(' ').filterTo(mutableSetOf(), String::isNotEmpty)
