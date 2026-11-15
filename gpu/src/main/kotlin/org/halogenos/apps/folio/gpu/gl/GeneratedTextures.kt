// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.gl

import android.graphics.Bitmap
import android.graphics.Canvas
import android.opengl.GLES30
import android.opengl.GLUtils
import kotlin.reflect.KClass
import kotlin.reflect.cast
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.gpu.GlBudget
import org.halogenos.apps.folio.gpu.WorkingFormat
import org.halogenos.apps.folio.gpu.graph.TextureContent

fun interface TextureDrawer<C : TextureContent> {
    fun draw(content: C, size: PixelSize, into: GlTexture)
}

class RasterDrawer<C : TextureContent>(private val paint: Canvas.(C) -> Unit) : TextureDrawer<C> {
    override fun draw(content: C, size: PixelSize, into: GlTexture) {
        val bitmap = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
        try {
            Canvas(bitmap).paint(content)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, into.id)
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
            checkGl("Uploading a raster of ${size.width} x ${size.height}")
        } finally {
            bitmap.recycle()
        }
    }
}

class GeneratedTextureKind<C : TextureContent>(val content: KClass<C>, private val drawer: TextureDrawer<C>) {
    internal fun draw(content: TextureContent, size: PixelSize, into: GlTexture) =
        drawer.draw(this.content.cast(content), size, into)
}

inline fun <reified C : TextureContent> generatedTexture(drawer: TextureDrawer<C>): GeneratedTextureKind<C> =
    GeneratedTextureKind(C::class, drawer)

class GeneratedTextures private constructor(
    private val byContent: Map<KClass<out TextureContent>, GeneratedTextureKind<*>>,
) {
    operator fun plus(kind: GeneratedTextureKind<*>): GeneratedTextures {
        require(kind.content !in byContent) { "${kind.content.simpleName} has a drawer already" }
        return GeneratedTextures(byContent + (kind.content to kind))
    }

    internal fun create(content: TextureContent, size: PixelSize, budget: GlBudget): GeneratedTexture {
        val kind = requireNotNull(byContent[content::class]) { "No drawer fills ${content::class.simpleName}" }
        val charge = budget.charge(WorkingFormat.RGBA8.bytes(size))
        try {
            val texture = GlTexture.create(TextureTarget.TEXTURE_2D, TextureFilter.NEAREST)
            try {
                kind.draw(content, size, texture)
                return GeneratedTexture(texture, charge)
            } catch (failure: Throwable) {
                texture.close()
                throw failure
            }
        } catch (failure: Throwable) {
            charge.close()
            throw failure
        }
    }

    companion object {
        val NONE = GeneratedTextures(emptyMap())
    }
}

internal class GeneratedTexture(val texture: GlTexture, private val charge: GlBudget.Charge) : AutoCloseable {
    override fun close() {
        texture.close()
        charge.close()
    }
}
