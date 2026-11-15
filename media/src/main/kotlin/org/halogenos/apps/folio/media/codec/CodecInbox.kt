// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.codec

import android.media.MediaCodec
import android.media.MediaFormat
import android.os.Handler
import android.os.HandlerThread
import java.util.concurrent.Executor
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.channels.Channel

internal sealed interface CodecEvent {
    class Input(val index: Int) : CodecEvent

    class Output(val index: Int, val offset: Int, val size: Int, val presentationUs: Long, val flags: Int) :
        CodecEvent {
        val payload: Boolean get() = size > 0 && flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0

        val ended: Boolean get() = flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
    }

    class FormatChanged(val format: MediaFormat) : CodecEvent

    class Failed(val failure: MediaCodec.CodecException) : CodecEvent
}

internal class CodecInbox(threadName: String) : AutoCloseable {
    private val thread = HandlerThread(threadName).apply { start() }
    private var accepting = true

    val handler = Handler(thread.looper)

    val dispatcher = Executor { check(handler.post(it)) { "The codec thread has quit" } }.asCoroutineDispatcher()

    var events = Channel<CodecEvent>(Channel.UNLIMITED)
        private set

    val callback = object : MediaCodec.Callback() {
        override fun onInputBufferAvailable(codec: MediaCodec, index: Int) = deliver(CodecEvent.Input(index))

        override fun onOutputBufferAvailable(codec: MediaCodec, index: Int, info: MediaCodec.BufferInfo) =
            deliver(CodecEvent.Output(index, info.offset, info.size, info.presentationTimeUs, info.flags))

        override fun onError(codec: MediaCodec, failure: MediaCodec.CodecException) =
            events.trySend(CodecEvent.Failed(failure)).getOrThrow()

        override fun onOutputFormatChanged(codec: MediaCodec, format: MediaFormat) =
            deliver(CodecEvent.FormatChanged(format))
    }

    fun restart() {
        events = Channel(Channel.UNLIMITED)
        accepting = false
        check(handler.post { accepting = true }) { "The codec thread has quit" }
    }

    override fun close() = check(thread.quitSafely()) { "The codec thread has quit already" }

    private fun deliver(event: CodecEvent) {
        if (accepting) events.trySend(event).getOrThrow()
    }
}
