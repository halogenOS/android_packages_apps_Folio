// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.playback

import kotlin.time.Duration.Companion.milliseconds
import org.halogenos.apps.folio.core.time.MonotonicClock
import org.halogenos.apps.folio.core.time.MonotonicTime
import org.halogenos.apps.folio.core.video.ResultTime

internal data class HeardPosition(val result: ResultTime, val at: MonotonicTime) {
    fun positionAt(now: MonotonicTime): ResultTime = result + now.since(at)
}

internal interface HeardAudio {
    val underruns: Int

    val written: ResultTime

    val complete: Boolean

    fun heard(): HeardPosition?
}

internal class PlaybackClock(start: ResultTime, private val clock: MonotonicClock, waitsForAudio: Boolean) {
    private val started = clock.now()
    private var reached = start
    private var lastRead: MonotonicTime? = null
    private var waiting = waitsForAudio
    private var audio: HeardAudio? = null
    private var systemAnchor: HeardPosition? = null
    private var underruns = 0
    private var stalled: ResultTime? = null
    private var lastAdvance: HeardPosition? = null

    @Synchronized
    fun follow(audio: HeardAudio) {
        this.audio = audio
        underruns = audio.underruns
        stalled = null
        lastAdvance = null
    }

    @Synchronized
    fun dropAudio() {
        audio = null
        waiting = false
        stalled = null
        lastAdvance = null
    }

    @Synchronized
    fun read(): ResultTime {
        val now = clock.now()
        val heard = audio?.let { heardAt(it, now) }
        val holding = stalled != null || (waiting && now - started < SILENCE_UNTIL_PICTURE_PLAYS_ON_WITHOUT_AUDIO)
        val candidate = when {
            heard != null -> heard.also { systemAnchor = null }
            holding -> reached
            else -> {
                val anchor = systemAnchor ?: HeardPosition(reached, lastRead ?: now).also { systemAnchor = it }
                anchor.positionAt(now)
            }
        }
        if (heard != null || !holding) waiting = false
        reached = maxOf(reached, candidate)
        lastRead = now
        return reached
    }

    private fun heardAt(audio: HeardAudio, now: MonotonicTime): ResultTime? {
        val heard = audio.heard() ?: return null
        if (audio.underruns > underruns) {
            underruns = audio.underruns
            if (!audio.complete) stalled = heard.result
        }
        stalled?.let { if (heard.result > it) stalled = null else return heard.result }
        val since = lastAdvance?.takeIf { heard.result <= it.result }
            ?: HeardPosition(heard.result, now).also { lastAdvance = it }
        if (!audio.complete && now - since.at >= SILENCE_UNTIL_PICTURE_PLAYS_ON_WITHOUT_AUDIO) {
            dropAudio()
            return null
        }
        return minOf(heard.positionAt(now), audio.written)
    }

    private companion object {
        val SILENCE_UNTIL_PICTURE_PLAYS_ON_WITHOUT_AUDIO = 200.milliseconds
    }
}
