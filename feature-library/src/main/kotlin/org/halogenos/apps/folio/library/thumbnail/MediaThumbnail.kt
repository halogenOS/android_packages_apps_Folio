// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.library.thumbnail

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.store.reads.orNull
import org.halogenos.apps.folio.store.thumbnails.ThumbnailCache
import org.halogenos.apps.folio.store.thumbnails.ThumbnailSide
import org.halogenos.apps.folio.store.thumbnails.ThumbnailVersion
import org.halogenos.apps.folio.ui.anchors.tileImage

@Composable
fun MediaThumbnail(
    file: MediaFile,
    thumbnails: ThumbnailCache,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    placeholder: Color = MaterialTheme.colorScheme.surfaceVariant,
) {
    var side by remember { mutableStateOf<ThumbnailSide?>(null) }
    Box(
        modifier.background(placeholder).onSizeChanged {
            if (it.width > 0 && it.height > 0) side = ThumbnailSide(maxOf(it.width, it.height))
        },
    ) {
        side?.let { requested ->
            val version = remember(file, requested) { ThumbnailVersion.of(file, requested) }
            key(version) {
                val bitmap by produceState(thumbnails.cached(version)) {
                    if (value == null) value = thumbnails.load(version).orNull()
                }
                val image = remember(bitmap) { bitmap?.asImageBitmap() }
                image?.let { shown ->
                    Image(shown, null, Modifier.fillMaxSize().tileImage(shown), contentScale = contentScale)
                }
            }
        }
    }
}
