// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.view

import android.graphics.SurfaceTexture
import android.view.Surface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal class TextureSurface(val surface: Surface, val texture: SurfaceTexture) {
    fun release() {
        try {
            surface.release()
        } finally {
            texture.release()
        }
    }

    fun releaseAfter(detaching: Deferred<Unit>, scope: CoroutineScope): Job =
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                detaching.join()
            } finally {
                release()
            }
        }
}
