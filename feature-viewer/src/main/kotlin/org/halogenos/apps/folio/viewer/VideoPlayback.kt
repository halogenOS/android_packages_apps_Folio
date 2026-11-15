// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import android.content.Context
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Looper
import android.view.Surface
import androidx.compose.runtime.RememberObserver
import java.io.IOException
import kotlin.time.Duration.Companion.nanoseconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.halogenos.apps.folio.core.inspection.Presentation
import org.halogenos.apps.folio.core.video.ClockAnchor
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.ProgressClock
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.core.video.sinceStart
import org.halogenos.apps.folio.inspection.FrameInspection
import org.halogenos.apps.folio.inspection.Handover
import org.halogenos.apps.folio.inspection.InspectedPlayer
import org.halogenos.apps.folio.inspection.SteppedFrames
import org.halogenos.apps.folio.inspection.extensions.android.media.isAt
import org.halogenos.apps.folio.inspection.extensions.android.media.length
import org.halogenos.apps.folio.inspection.extensions.android.media.position
import org.halogenos.apps.folio.inspection.extensions.android.media.seekExactly
import org.halogenos.apps.folio.inspection.extensions.android.media.toClockAnchor
import org.halogenos.apps.folio.logging.warn
import org.halogenos.apps.folio.store.positions.PlaybackPositions
import org.halogenos.apps.folio.store.settings.ViewerSettings
import org.halogenos.apps.folio.viewer.PlaybackMotion.Paused
import org.halogenos.apps.folio.viewer.PlaybackMotion.Playing
import org.halogenos.apps.folio.viewer.PlaybackMotion.Starting
import org.halogenos.apps.folio.viewer.PlaybackPhase.Opened

private val unsupportedContent = setOf(MediaPlayer.MEDIA_ERROR_UNSUPPORTED, MediaPlayer.MEDIA_ERROR_MALFORMED)

private fun playerFailureOf(what: Int, extra: Int): PlaybackFailure =
    if (extra in unsupportedContent) PlaybackFailure.Unsupported else PlaybackFailure.PlayerError(what, extra)

private data class RestingPosition(val position: SourceTime, val end: SourceTime)

private class PlayerSeek(val time: SourceTime) {
    val done = CompletableDeferred<Boolean>()
}

internal class VideoPlayback(
    private val context: Context,
    private val source: Uri,
    positions: PlaybackPositions,
    settings: StateFlow<ViewerSettings>,
) : RememberObserver {
    init {
        check(Looper.getMainLooper().isCurrentThread) { "Video playback runs on the main thread" }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val focus = PlaybackAudioFocus(context.getSystemService(AudioManager::class.java), onLoss = ::pause)
    private val memory = PositionMemory(positions, source, settings, scope)
    private val phase = MutableStateFlow<PlaybackPhase>(PlaybackPhase.Opening)
    private val seeks = ArrayDeque<PlayerSeek>()
    private var player: MediaPlayer? = MediaPlayer()
    private var surface: Surface? = null
    private val firstSurface = CompletableDeferred<Unit>()
    private val shownPlayer = ShownPlayer()

    val inspection = FrameInspection(context, source, SteppedFrames.OfSource)

    val state: StateFlow<PlaybackState> =
        combine(phase, inspection.state, memory.writeFailed, ::PlaybackState).stateIn(
            scope,
            SharingStarted.Eagerly,
            PlaybackState(phase.value, inspection.state.value, memory.writeFailed.value),
        )

    private val opened: Opened? get() = phase.value as? Opened

    init {
        player?.apply {
            setOnPreparedListener(::onPrepared)
            setOnMediaTimeDiscontinuityListener { _, timestamp -> onClockReport(timestamp.toClockAnchor()) }
            setOnSeekCompleteListener(::onSeekComplete)
            setOnCompletionListener { onCompleted() }
            setOnErrorListener { _, what, extra ->
                fail(playerFailureOf(what, extra))
                true
            }
        }
        inspection.connect(shownPlayer)
        scope.launch {
            firstSurface.await()
            player?.open()
        }
        scope.launch {
            state.map { it.restingPosition() }.distinctUntilChanged().filterNotNull().collect {
                memory.keep(it.position, it.end)
            }
        }
    }

    fun play() {
        val opened = opened?.takeIf { it.motion == Paused } ?: return
        phase.value = opened.copy(motion = Starting(inspection.target))
        scope.launch { start(inspection.handBack()) }
    }

    fun pause() = inspection.pause()

    fun seek(to: SourceTime) {
        val opened = opened ?: return
        val target = minOf(to, opened.end)
        when (opened.motion) {
            Paused -> inspection.seek(target, Presentation.KEYFRAME_FIRST)
            is Starting -> phase.value = opened.copy(motion = Starting(target))
            is Playing -> {
                player?.let { seekPlayer(it, PlayerSeek(target)) }
                phase.value = opened.copy(motion = Playing(ProgressClock(target), native = null))
            }
        }
    }

    fun skipBack(interval: MediaDuration) {
        val position = position() ?: return
        seek(if (position.sinceStart > interval) position - interval else SourceTime.START)
    }

    fun skipForward(interval: MediaDuration) {
        position()?.let { seek(it + interval) }
    }

    fun retry() {
        val player = player ?: return
        inspection.connect(null)
        abandonSeeks()
        player.reset()
        phase.value = PlaybackPhase.Opening
        inspection.connect(shownPlayer)
        player.open()
    }

    override fun onRemembered() = Unit

    override fun onForgotten() = close()

    override fun onAbandoned() = close()

    private fun close() {
        inspection.pause()
        opened?.let { memory.keep(inspection.target, it.end) }
        scope.cancel()
        inspection.close()
        abandonSeeks()
        player?.release()
        player = null
        focus.abandon()
    }

    private fun MediaPlayer.open() {
        try {
            setAudioAttributes(focus.attributes)
            setDataSource(context, source)
            setSurface(surface)
            prepareAsync()
        } catch (failure: IOException) {
            fail(PlaybackFailure.Unreadable(failure))
        } catch (failure: SecurityException) {
            fail(PlaybackFailure.Denied(failure))
        }
    }

    private fun onPrepared(prepared: MediaPlayer) {
        val duration = prepared.length ?: return fail(PlaybackFailure.Unsupported)
        scope.launch {
            inspection.seek(memory.startOf(SourceTime.START + duration), Presentation.EXACT)
            phase.value = Opened(duration, Paused)
        }
    }

    private fun start(handover: Handover) {
        val opened = opened ?: return
        val starting = opened.motion as? Starting ?: return
        val player = player ?: return
        when (handover) {
            Handover.PLAYER_SHOWN -> if (focus.request()) {
                val from = starting.position.takeIf { it < opened.end } ?: SourceTime.START
                if (!player.isAt(from)) seekPlayer(player, PlayerSeek(from))
                player.start()
                phase.value = opened.copy(motion = Playing(ProgressClock(from), native = null))
            } else {
                fail(PlaybackFailure.AudioFocusRefused)
            }
            Handover.OUTPUT_LOST -> {
                inspection.seek(starting.position, Presentation.EXACT)
                phase.value = opened.copy(motion = Paused)
            }
            Handover.PLAYER_UNRESPONSIVE -> fail(PlaybackFailure.PlayerUnresponsive)
        }
    }

    private fun onClockReport(anchor: ClockAnchor?) {
        val opened = opened ?: return
        val playing = opened.motion as? Playing ?: return
        phase.value = opened.copy(motion = playing.copy(native = anchor))
    }

    private fun onCompleted() {
        val opened = opened?.takeIf { it.motion is Playing } ?: return
        focus.abandon()
        inspection.seek(opened.end, Presentation.EXACT)
        phase.value = opened.copy(motion = Paused)
    }

    private fun seekPlayer(player: MediaPlayer, seek: PlayerSeek) {
        seeks.addLast(seek)
        if (seeks.size == 1) player.seekExactly(seek.time)
    }

    private fun onSeekComplete(player: MediaPlayer) {
        seeks.removeFirstOrNull()?.done?.complete(true)
        seeks.firstOrNull()?.let { player.seekExactly(it.time) }
    }

    private fun abandonSeeks() {
        seeks.forEach { it.done.complete(false) }
        seeks.clear()
    }

    private fun position(): SourceTime? = opened?.positionAt(System.nanoTime().nanoseconds, paused = inspection.target)

    private fun PlaybackState.restingPosition(): RestingPosition? {
        val opened = phase as? Opened ?: return null
        if (opened.motion != Paused || inspected.holding != null) return null
        return RestingPosition(inspected.target, opened.end)
    }

    private fun fail(cause: PlaybackFailure) {
        warn("The video could not be played: $cause", cause.exception)
        focus.abandon()
        abandonSeeks()
        phase.value = PlaybackPhase.Failed(cause)
    }

    private inner class ShownPlayer : InspectedPlayer {
        override fun pause(): SourceTime? {
            val opened = opened ?: return null
            val position = when (val motion = opened.motion) {
                Paused -> return null
                is Starting -> motion.position
                is Playing -> {
                    val player = player ?: return null
                    player.pause()
                    minOf(motion.progress.read(player.position), opened.end)
                }
            }
            focus.abandon()
            phase.value = opened.copy(motion = Paused)
            return position
        }

        override fun route(surface: Surface?) {
            this@VideoPlayback.surface = surface
            if (surface != null) firstSurface.complete(Unit)
            player?.setSurface(surface)
        }

        override suspend fun seekClosest(time: SourceTime): Boolean {
            val player = player?.takeIf { opened != null } ?: return false
            val seek = PlayerSeek(time)
            seekPlayer(player, seek)
            return seek.done.await()
        }
    }
}
