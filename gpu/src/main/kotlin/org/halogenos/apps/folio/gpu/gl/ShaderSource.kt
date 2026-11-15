// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.gl

import android.content.res.AssetManager

fun interface ShaderSource {
    fun read(file: String): String

    companion object {
        private const val DIRECTORY = "shaders"

        fun of(assets: AssetManager) = ShaderSource { file ->
            assets.open("$DIRECTORY/$file").bufferedReader().use { it.readText() }
        }
    }
}
