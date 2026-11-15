// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.result

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.halogenos.apps.folio.edit.video.KeptFrames
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.engine.filmstrip.Filmstrip
import org.halogenos.apps.folio.engine.filmstrip.FilmstripPlanner
import org.halogenos.apps.folio.engine.filmstrip.tileFor
import org.halogenos.apps.folio.ui.extensions.androidx.compose.ui.unit.toPixelSize

@Composable
internal fun ResultFilmstrip(facts: SourceFacts, filmstrip: Filmstrip, kept: KeptFrames, modifier: Modifier) {
    BoxWithConstraints(modifier) {
        val strip = IntSize(constraints.maxWidth, constraints.maxHeight).toPixelSize() ?: return@BoxWithConstraints
        val view = remember(facts, kept, strip) { FilmstripPlanner(facts).resultView(strip, kept) }
        LifecycleStartEffect(filmstrip, view) {
            filmstrip.show(view)
            onStopOrDispose { filmstrip.hide(view) }
        }
        val tiles by filmstrip.tiles.collectAsStateWithLifecycle()
        Row(Modifier.fillMaxSize()) {
            view.slots.forEach { slot ->
                key(slot.interval.start) {
                    val tileBackground = MaterialTheme.colorScheme.surfaceContainerHighest
                    Box(Modifier.weight(1f).fillMaxHeight().background(tileBackground)) {
                        tiles.tileFor(slot)?.let { tile ->
                            val image = remember(tile) { tile.image.asImageBitmap() }
                            Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        }
                    }
                }
            }
        }
    }
}
