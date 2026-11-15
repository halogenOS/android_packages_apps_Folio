// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import org.halogenos.apps.folio.engine.preview.thread.checkMainThread

internal enum class FocusReaction {
    PAUSE,
    DUCK,
    RESTORE,
    ;

    companion object {
        fun of(change: Int): FocusReaction = when (change) {
            AudioManager.AUDIOFOCUS_LOSS, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> PAUSE
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> DUCK
            else -> RESTORE
        }
    }
}

internal class AudioFocusGate(
    private val context: Context,
    private val pause: () -> Unit,
    private val duck: (Boolean) -> Unit,
) {
    private val manager = context.getSystemService(AudioManager::class.java)
    private val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(movieAudioAttributes)
        .setOnAudioFocusChangeListener(::changed, Handler(Looper.getMainLooper()))
        .build()
    private val becomingNoisy = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (held && intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) pause()
        }
    }
    private var held = false

    fun acquire(): Boolean {
        checkMainThread()
        if (held) return true
        if (manager.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return false
        held = true
        duck(false)
        val noisy = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        context.registerReceiver(becomingNoisy, noisy, Context.RECEIVER_NOT_EXPORTED)
        return true
    }

    fun release() {
        checkMainThread()
        if (!held) return
        held = false
        context.unregisterReceiver(becomingNoisy)
        manager.abandonAudioFocusRequest(request)
    }

    private fun changed(change: Int) {
        if (!held) return
        when (FocusReaction.of(change)) {
            FocusReaction.PAUSE -> pause()
            FocusReaction.DUCK -> duck(true)
            FocusReaction.RESTORE -> duck(false)
        }
    }
}
