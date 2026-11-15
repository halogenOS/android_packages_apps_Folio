// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.halogenos.apps.folio.photoeditor.save.SavedPhoto
import org.halogenos.apps.folio.ui.AppTheme
import org.halogenos.apps.folio.ui.R as UiR

@Composable
fun PhotoEditor(session: EditorSession, onFinished: (SavedPhoto?) -> Unit) {
    val phase by session.phase.collectAsStateWithLifecycle()
    val finish by rememberUpdatedState(onFinished)
    LaunchedEffect(phase) { (phase as? EditorPhase.Finished)?.let { finish(it.saved) } }
    AppTheme(dark = true) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            when (val shown = phase) {
                EditorPhase.Opening -> Box(Modifier.fillMaxSize().background(Color.Black), Alignment.Center) {
                    CircularProgressIndicator()
                }
                is EditorPhase.Unopenable -> Unopenable(shown.failure) { finish(null) }
                is EditorPhase.Editing -> EditorScreen(shown.edit)
                is EditorPhase.Finished -> Box(Modifier.fillMaxSize().background(Color.Black))
            }
        }
    }
}

@Composable
fun EditorRefused(failure: OpenFailure, onClose: () -> Unit) {
    AppTheme(dark = true) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Unopenable(failure, onClose)
        }
    }
}

@Composable
private fun Unopenable(failure: OpenFailure, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    Column(
        Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(failure.message),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        TextButton(onClick = onClose) { Text(stringResource(UiR.string.close)) }
    }
}
