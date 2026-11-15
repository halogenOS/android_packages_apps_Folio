// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import java.io.IOException
import kotlin.time.Duration.Companion.nanoseconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.halogenos.apps.folio.core.video.ClockAnchor
import org.halogenos.apps.folio.core.video.ProgressClock
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.engine.preview.audio.movieAudioAttributes
import org.halogenos.apps.folio.engine.preview.audio.movieVolume
import org.halogenos.apps.folio.inspection.InspectedPlayer
import org.halogenos.apps.folio.inspection.extensions.android.media.isAt
import org.halogenos.apps.folio.inspection.extensions.android.media.length
import org.halogenos.apps.folio.inspection.extensions.android.media.position
import org.halogenos.apps.folio.inspection.extensions.android.media.seekExactly
import org.halogenos.apps.folio.inspection.extensions.android.media.toClockAnchor
import org.halogenos.apps.folio.logging.warn

internal enum class PlayerPhase(val opened: Boolean) {
    OPENING(opened = false),
    PAUSED(opened = true),
    PLAYING(opened = true),
    FAILED(opened = false),
}

internal class PlaybackPlayer(private val context: Context, private val source: Uri) : InspectedPlayer {
    private class Seek(val time: SourceTime) {
        val done = CompletableDeferred<Boolean>()
    }

    private val player = MediaPlayer()
    private val seeks = ArrayDeque<Seek>()
    private val phaseState = MutableStateFlow(PlayerPhase.OPENING)
    private var progress = ProgressClock(SourceTime.START)
    private var anchor: ClockAnchor? = null
    private var opened = false

    val phase: StateFlow<PlayerPhase> = phaseState.asStateFlow()

    val position: SourceTime
        get() = progress.read(anchor?.positionAt(System.nanoTime().nanoseconds) ?: player.position)

    init {
        player.setOnPreparedListener { prepared ->
            if (prepared.length == null) fail() else phaseState.value = PlayerPhase.PAUSED
        }
        player.setOnMediaTimeDiscontinuityListener { _, timestamp -> anchor = timestamp.toClockAnchor() }
        player.setOnSeekCompleteListener { seeking ->
            seeks.removeFirstOrNull()?.done?.complete(true)
            seeks.firstOrNull()?.let { seeking.seekExactly(it.time) }
        }
        player.setOnCompletionListener {
            if (phaseState.value == PlayerPhase.PLAYING) phaseState.value = PlayerPhase.PAUSED
        }
        player.setOnErrorListener { _, what, extra ->
            warn("The preview player failed with error $what, extra $extra")
            fail()
            true
        }
    }

    fun start(from: SourceTime) {
        if (phaseState.value != PlayerPhase.PAUSED) return
        if (!player.isAt(from)) seek(Seek(from))
        player.start()
        phaseState.value = PlayerPhase.PLAYING
    }

    fun duck(ducked: Boolean) = movieVolume(ducked).let { player.setVolume(it, it) }

    override fun pause(): SourceTime? {
        if (phaseState.value != PlayerPhase.PLAYING) return null
        val reached = position
        player.pause()
        phaseState.value = PlayerPhase.PAUSED
        return reached
    }

    override fun route(surface: Surface?) {
        player.setSurface(surface)
        if (surface != null && !opened) open()
    }

    override suspend fun seekClosest(time: SourceTime): Boolean {
        if (!phaseState.value.opened) return false
        return Seek(time).also(::seek).done.await()
    }

    fun retry() {
        abandonSeeks()
        player.reset()
        phaseState.value = PlayerPhase.OPENING
        opened = false
    }

    fun fail() {
        abandonSeeks()
        phaseState.value = PlayerPhase.FAILED
    }

    fun release() {
        abandonSeeks()
        player.release()
    }

    private fun open() {
        opened = true
        try {
            player.setAudioAttributes(movieAudioAttributes)
            player.setDataSource(context, source)
            player.prepareAsync()
        } catch (failure: IOException) {
            warn("The preview player cannot read the source", failure)
            fail()
        } catch (failure: SecurityException) {
            warn("The preview player may not read the source", failure)
            fail()
        }
    }

    private fun seek(seek: Seek) {
        anchor = null
        progress = ProgressClock(seek.time)
        seeks.addLast(seek)
        if (seeks.size == 1) player.seekExactly(seek.time)
    }

    private fun abandonSeeks() {
        seeks.forEach { it.done.complete(false) }
        seeks.clear()
    }
}
