// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import org.halogenos.apps.folio.engine.preview.video.VideoLane
import org.halogenos.apps.folio.gpu.GlFailure
import org.halogenos.apps.folio.media.decode.DecodeFailure

internal class PlanLanes(private val retiring: CoroutineScope, private val newLane: () -> VideoLane) {
    var current = newLane()
        private set

    var retirement: Deferred<Unit>? = null
        private set

    fun open(opened: () -> Unit, failed: (TransportFailure) -> Unit) {
        val opening = current
        val earlier = retirement
        opening.scope.launch(start = CoroutineStart.UNDISPATCHED) {
            earlier?.await()
            val failure = opening.openedOrFailure()
            ensureActive()
            if (failure == null) opened() else failed(failure)
        }
    }

    fun replace() {
        retire()
        current = newLane()
    }

    fun retire() {
        val retired = current.also(VideoLane::cancelWork)
        val earlier = retirement
        retirement = retiring.async {
            earlier?.await()
            retired.release()
        }
    }

    private suspend fun VideoLane.openedOrFailure(): TransportFailure? = try {
        open()
        null
    } catch (failure: GlFailure) {
        TransportFailure.Gl(failure)
    } catch (failure: DecodeFailure) {
        TransportFailure.Media(failure)
    }
}
