// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.core.video.sinceStart
import org.halogenos.apps.folio.inspection.InspectedPlayer

class TestPlayer(source: Uri) : InspectedPlayer, AutoCloseable {
    private val player = MediaPlayer()
    private val prepared = CompletableDeferred<Unit>()
    private var seeking: CompletableDeferred<Boolean>? = null

    private val position: SourceTime
        get() = SourceTime.START + MediaDuration.ofMilliseconds(player.currentPosition.toLong())

    init {
        player.setOnPreparedListener { check(prepared.complete(Unit)) { "The player prepared twice" } }
        player.setOnSeekCompleteListener { seeking?.complete(true) }
        player.setOnErrorListener { _, what, extra ->
            prepared.completeExceptionally(IOException("The test player stopped with error $what ($extra)"))
            seeking?.complete(false)
            true
        }
        player.setDataSource(targetContext, source)
        player.prepareAsync()
    }

    fun awaitPrepared() = runBlocking { prepared.await() }

    fun start() = player.start()

    override fun pause(): SourceTime? {
        if (!player.isPlaying) return null
        player.pause()
        return position
    }

    override fun route(surface: Surface?) = player.setSurface(surface)

    override suspend fun seekClosest(time: SourceTime): Boolean {
        val done = CompletableDeferred<Boolean>().also { seeking = it }
        player.seekTo(time.sinceStart.duration.inWholeMilliseconds, MediaPlayer.SEEK_CLOSEST)
        return done.await()
    }

    override fun close() = player.release()
}
