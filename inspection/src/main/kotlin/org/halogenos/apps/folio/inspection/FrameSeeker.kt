// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.inspection

import android.content.Context
import android.net.Uri
import android.view.Surface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.inspection.Presentation
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.media.decode.DecodeFailure
import org.halogenos.apps.folio.media.decode.DecodeTarget
import org.halogenos.apps.folio.media.decode.DeviceDecoder
import org.halogenos.apps.folio.media.decode.FrameCodecs
import org.halogenos.apps.folio.media.decode.FrameDecoder
import org.halogenos.apps.folio.media.decode.IndexedVideo
import org.halogenos.apps.folio.media.decode.Rendered

internal enum class PlayerOutput {
    NONE,
    SHOWN,
    AWAY,
}

internal class FrameSeeker(
    private val context: Context,
    private val source: Uri,
    private val codecs: FrameCodecs,
    private val scope: CoroutineScope,
) {
    enum class Result {
        PRESENTED,
        OUTPUT_CHANGED,
        SUPERSEDED,
        PLAYER_UNRESPONSIVE,
    }

    private inner class Turn(
        val player: InspectedPlayer,
        val decoder: DeviceDecoder,
        private val current: () -> Boolean,
        private val superseded: suspend () -> Unit,
    ) {
        val version = generation.value

        val moved: Boolean get() = generation.value != version

        val ended: Result get() = if (moved) Result.OUTPUT_CHANGED else Result.SUPERSEDED

        fun valid(): Boolean = !moved && current()

        suspend fun <T : Any> whileValid(block: suspend () -> T): T? = coroutineScope {
            select<T?> {
                async { block() }.onAwait { it }
                async { superseded() }.onAwait { null }
                async { generation.first { it != version } }.onAwait { null }
            }.also { coroutineContext.cancelChildren() }
        }
    }

    private val generation = MutableStateFlow(0)
    private val routed = MutableStateFlow(PlayerOutput.NONE)
    private val parking = PlayerParking()
    private var outputs: FrameOutputs? = null
    private var decoder: FrameDecoder? = null

    val playerOutput: StateFlow<PlayerOutput> = routed.asStateFlow()

    var cleanup: Job? = null
        private set

    fun outputsChanged(outputs: FrameOutputs?) {
        generation.update { it + 1 }
        this.outputs = outputs
        if (outputs == null) routed.value = PlayerOutput.NONE
        retireDecoder()
    }

    suspend fun attachPlayer(player: InspectedPlayer, valid: () -> Boolean = { true }): Boolean {
        if (!valid()) return false
        cleanup?.join()
        val surface = outputs?.front?.takeIf { valid() } ?: return false
        player.route(surface)
        routed.value = PlayerOutput.SHOWN
        return true
    }

    suspend fun handBack(player: InspectedPlayer, time: SourceTime): Result = withContext(NonCancellable) {
        val version = generation.value
        val inspecting = routed.value != PlayerOutput.SHOWN
        if (inspecting) retireDecoder()
        val result = when {
            version != generation.value || !attachPlayer(player) -> Result.OUTPUT_CHANGED
            inspecting -> seekPlayer(player, time)
            else -> Result.PRESENTED
        }
        if (version != generation.value) Result.OUTPUT_CHANGED else result
    }

    suspend fun inspect(
        player: InspectedPlayer,
        target: DecodeTarget,
        video: IndexedVideo,
        current: () -> Boolean,
        superseded: suspend () -> Unit,
    ): Result = withContext(NonCancellable) {
        val turn = Turn(player, video.requireDecoder(), current, superseded)
        if (outputs == null) return@withContext Result.OUTPUT_CHANGED
        if (routed.value != PlayerOutput.AWAY) {
            player.route(parking.surfaceFor(video.size, turn.decoder) { routeAwayFromParking(player) })
            routed.value = PlayerOutput.AWAY
        }
        cleanup?.join()
        try {
            present(turn, target)
        } catch (failure: DecodeFailure) {
            retireDecoder()
            throw failure
        }
    }

    suspend fun seekPlayer(player: InspectedPlayer, time: SourceTime): Result =
        if (player.seekClosest(time)) Result.PRESENTED else Result.PLAYER_UNRESPONSIVE

    fun playerReleased() {
        parking.release()
        routed.value = PlayerOutput.NONE
    }

    private suspend fun present(turn: Turn, target: DecodeTarget): Result {
        var request = target
        while (true) {
            val current = outputs?.takeUnless { turn.moved } ?: return Result.OUTPUT_CHANGED
            val surface = current.back ?: return Result.OUTPUT_CHANGED
            val marker = System.nanoTime()
            val rendered = turn.whileValid { render(turn, request, surface, marker) }
            if (rendered == null || rendered == Rendered.NOTHING) return turn.ended
            val frame = current.offer(marker, turn::valid)
            val shown = try {
                turn.whileValid { frame.shown.await() }
            } finally {
                current.withdraw(frame)
            }
            if (shown == null || turn.moved) return turn.ended
            if (rendered != Rendered.KEYFRAME) return Result.PRESENTED
            request = request.copy(presentation = Presentation.EXACT)
        }
    }

    private suspend fun render(turn: Turn, target: DecodeTarget, surface: Surface, marker: Long): Rendered {
        val renderer = decoder ?: newDecoder(turn)
        return try {
            renderer.render(target, surface, marker, turn::valid)
        } catch (lost: DecodeFailure.ResourcesLost) {
            if (turn.moved || !stopParking(turn.player)) throw lost
            retireDecoder()
            cleanup?.join()
            if (turn.moved) Rendered.NOTHING else newDecoder(turn).render(target, surface, marker, turn::valid)
        }
    }

    private fun newDecoder(turn: Turn): FrameDecoder =
        FrameDecoder(
            context,
            source,
            maxCodecs = minOf(FrameOutputs.COUNT, turn.decoder.instances),
            codecs = codecs,
            freeCodec = { withContext(Dispatchers.Main) { !turn.moved && stopParking(turn.player) } },
        ).also { decoder = it }

    private fun routeAwayFromParking(player: InspectedPlayer) {
        if (routed.value == PlayerOutput.AWAY) player.route(null)
    }

    private fun stopParking(player: InspectedPlayer): Boolean = parking.stop().also { if (it) player.route(null) }

    private fun retireDecoder() {
        val retired = decoder ?: return
        decoder = null
        val earlier = cleanup
        cleanup = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            withContext(NonCancellable) {
                earlier?.join()
                retired.close()
            }
        }
    }
}
