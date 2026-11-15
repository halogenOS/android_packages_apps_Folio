// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.save

import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import org.halogenos.apps.folio.engine.export.run.SavedMedia
import org.halogenos.apps.folio.store.library.MediaResolver
import org.halogenos.apps.folio.store.library.SavedCopyFacts
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.ui.AppIconImage
import org.halogenos.apps.folio.ui.extensions.kotlin.time.toClockTime
import org.halogenos.apps.folio.videoeditor.R

private const val POSTER_PLACEHOLDER_RATIO = 16f / 9f
private const val DURATION_SCRIM_ALPHA = 0.6f
private val PosterShape = RoundedCornerShape(20.dp)
private val TagShape = RoundedCornerShape(8.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SavedCopySheet(media: SavedMedia, resolver: MediaResolver, onDone: () -> Unit) {
    val context = LocalContext.current
    val posterSide = LocalWindowInfo.current.containerSize.width
    val facts by produceState<SavedCopyFacts?>(null, media, posterSide) {
        value = resolver.savedCopyFacts(media.uri.toUri(), Size(posterSide, posterSide))
    }
    var openFailed by rememberSaveable { mutableStateOf(false) }
    ModalBottomSheet(onDone) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                Modifier.size(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                AppIconImage(AppIcon.CHECK, size = 28.dp, tint = MaterialTheme.colorScheme.onPrimary)
            }
            Text(
                stringResource(R.string.video_saved_title),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
            )
            Poster(facts)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SaveTag(stringResource(R.string.video_saved_original_kept))
                facts?.size?.let { SaveTag(it.text()) }
            }
            if (openFailed) {
                Text(
                    stringResource(R.string.video_saved_open_failed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                TextButton(onDone, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.video_saved_done)) }
                Button({ openFailed = !context.open(media) }, Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.video_saved_open_copy))
                }
            }
        }
    }
}

@Composable
private fun Poster(facts: SavedCopyFacts?) {
    val frame = facts?.poster?.asImageBitmap()
    val locale = LocalConfiguration.current.locales[0]
    Box(
        Modifier.heightIn(max = 220.dp)
            .aspectRatio(frame?.let { it.width.toFloat() / it.height } ?: POSTER_PLACEHOLDER_RATIO)
            .clip(PosterShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        frame?.let { Image(it, null, Modifier.matchParentSize(), contentScale = ContentScale.Fit) }
        facts?.duration?.let {
            Surface(
                Modifier.align(Alignment.BottomEnd).padding(8.dp),
                shape = TagShape,
                color = MaterialTheme.colorScheme.scrim.copy(alpha = DURATION_SCRIM_ALPHA),
            ) {
                Text(
                    it.toClockTime(locale),
                    Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                )
            }
        }
    }
}

@Composable
internal fun SaveTag(text: String) {
    Surface(shape = TagShape, color = MaterialTheme.colorScheme.secondaryContainer) {
        Text(
            text,
            Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}
