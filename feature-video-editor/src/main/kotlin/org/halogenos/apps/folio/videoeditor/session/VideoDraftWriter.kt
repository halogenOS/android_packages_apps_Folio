// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.session

import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.halogenos.apps.folio.edit.draft.VideoDraft

private val PLAYHEAD_WRITE_PAUSE = 500.milliseconds

internal enum class DraftWriteState {
    WRITTEN,
    FAILED,
}

internal class VideoDraftWriter(
    private val scope: CoroutineScope,
    private val drafts: StateFlow<VideoDraft>,
    private val playheadPause: suspend () -> Unit = { delay(PLAYHEAD_WRITE_PAUSE) },
    private val write: suspend (VideoDraft) -> Unit,
) {
    private val mutableState = MutableStateFlow(DraftWriteState.WRITTEN)
    private val turns = Mutex()
    private var stored: VideoDraft = drafts.value
    private var stopped = false
    private var playheadWrite: Job? = null

    val state: StateFlow<DraftWriteState> = mutableState.asStateFlow()

    private val writing = scope.launch {
        drafts.collect { latest ->
            val last = stored
            when {
                latest == last -> Unit
                latest.copy(sourcePosition = last.sourcePosition) == last -> writePlayheadAfterPause()
                else -> flush()
            }
        }
    }

    suspend fun flush() = turns.withLock { if (!stopped) writeLatest() }

    suspend fun stop() {
        writing.cancelAndJoin()
        playheadWrite?.cancelAndJoin()
        turns.withLock {
            if (!stopped) writeLatest()
            stopped = true
        }
    }

    private fun writePlayheadAfterPause() {
        if (playheadWrite?.isActive == true) return
        playheadWrite = scope.launch {
            playheadPause()
            flush()
        }
    }

    private suspend fun writeLatest() {
        val latest = drafts.value
        if (latest == stored) return
        mutableState.value = try {
            write(latest)
            stored = latest
            DraftWriteState.WRITTEN
        } catch (_: IOException) {
            DraftWriteState.FAILED
        }
    }
}
