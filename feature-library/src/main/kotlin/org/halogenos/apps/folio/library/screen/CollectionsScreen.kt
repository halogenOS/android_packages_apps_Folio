// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.library.screen

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.halogenos.apps.folio.core.library.LibraryCollection
import org.halogenos.apps.folio.library.R
import org.halogenos.apps.folio.library.thumbnail.MediaThumbnail
import org.halogenos.apps.folio.store.thumbnails.ThumbnailCache
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.ui.AppIconImage

private const val ALBUM_COVER_ASPECT = 1.15f
private val albumCorner = RoundedCornerShape(16.dp)

@Composable
internal fun CollectionsScreen(
    collections: LibraryBody.Collections,
    thumbnails: ThumbnailCache,
    onOpen: (LibraryCollection) -> Unit,
) {
    LazyVerticalGrid(
        GridCells.Fixed(2),
        contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(horizontal = 8.dp)) {
                CollectionRow(R.string.favorites, AppIcon.FAVORITE, collections.favorites) {
                    onOpen(LibraryCollection.Favorites)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                CollectionRow(R.string.trash, AppIcon.TRASH, collections.trashed) { onOpen(LibraryCollection.Trash) }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    stringResource(R.string.albums),
                    Modifier.padding(top = 22.dp, bottom = 2.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleSmall,
                )
            }
        }
        items(collections.albums, key = { it.album.id }) { summary ->
            Column(
                Modifier.clip(albumCorner)
                    .clickable(role = Role.Button) { onOpen(LibraryCollection.InAlbum(summary.album)) }
                    .padding(bottom = 8.dp),
            ) {
                MediaThumbnail(
                    summary.cover,
                    thumbnails,
                    Modifier.fillMaxWidth().aspectRatio(ALBUM_COVER_ASPECT).clip(albumCorner),
                )
                Text(
                    summary.album.name,
                    Modifier.padding(start = 4.dp, top = 8.dp),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(R.string.count_items, summary.count),
                    Modifier.padding(start = 4.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CollectionRow(@StringRes name: Int, icon: AppIcon, count: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        AppIconImage(icon, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)) {
            Text(stringResource(name), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.count_items, count),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
