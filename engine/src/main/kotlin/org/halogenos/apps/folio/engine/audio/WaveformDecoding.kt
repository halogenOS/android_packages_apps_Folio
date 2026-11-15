// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.audio

import android.content.Context
import android.net.Uri
import org.halogenos.apps.folio.engine.source.readAddedAudioTrack
import org.halogenos.apps.folio.engine.source.readOriginalAudioTrack
import org.halogenos.apps.folio.media.audio.source.AcceptedAudioInput
import org.halogenos.apps.folio.media.audio.source.DecodedAudioOutput
import org.halogenos.apps.folio.media.audio.source.SourceAudioDecoder
import org.halogenos.apps.folio.media.decode.CodecBudget
import org.halogenos.apps.folio.store.library.toUri

suspend fun decodeOriginalAudio(context: Context, source: Uri, codecs: CodecBudget, output: DecodedAudioOutput) {
    val track = checkNotNull(readOriginalAudioTrack(context, source)) { "The source has no audio track" }
    SourceAudioDecoder(context, source, track, codecs).decode(output).requireDecoded()
}

suspend fun decodeAddedAudio(
    context: Context,
    added: AcceptedAudioInput,
    codecs: CodecBudget,
    output: DecodedAudioOutput,
) {
    val track = readAddedAudioTrack(context, added)
    SourceAudioDecoder(context, added.input.uri.toUri(), track, codecs).decode(output).requireDecoded()
}
