// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.library.grid

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import org.halogenos.apps.folio.core.library.TimelineRowKind
import org.halogenos.apps.folio.core.media.MediaItem
import org.halogenos.apps.folio.core.media.MediaKind
import org.halogenos.apps.folio.library.R
import org.halogenos.apps.folio.library.thumbnail.MediaThumbnail
import org.halogenos.apps.folio.store.thumbnails.ThumbnailCache
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.ui.AppIconImage
import org.halogenos.apps.folio.ui.anchors.tileAnchor
import org.halogenos.apps.folio.ui.extensions.kotlin.time.toClockTime

private val scrim = Color.Black.copy(alpha = 0.6f)

@Composable
internal fun MediaTile(
    item: MediaItem,
    kind: TimelineRowKind,
    thumbnails: ThumbnailCache,
    selected: Boolean,
    selecting: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Box(
        Modifier.fillMaxWidth()
            .aspectRatio(kind.aspectRatio)
            .tileAnchor(item.key, TimelineSpacing.tileCorner, MaterialTheme.colorScheme.surfaceVariant)
            .clip(RoundedCornerShape(TimelineSpacing.tileCorner))
            .semantics {
                item.name?.let { contentDescription = it }
                this.selected = selected
                onLongClick {
                    onLongClick()
                    true
                }
            }
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        MediaThumbnail(item, thumbnails, Modifier.fillMaxSize())
        if (item.kind == MediaKind.VIDEO) VideoBadge(item, Modifier.align(Alignment.BottomEnd))
        item.expires?.takeIf { item.trashed }?.let { RemovalDate(it, Modifier.align(Alignment.TopStart)) }
        if (item.favorite && !selecting) {
            AppIconImage(AppIcon.FAVORITE, Modifier.align(Alignment.BottomStart).padding(7.dp), 16.dp, Color.White)
        }
        if (selecting) SelectionMark(selected, Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun VideoBadge(item: MediaItem, modifier: Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    Row(
        modifier.padding(5.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(scrim)
            .padding(horizontal = 5.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        AppIconImage(AppIcon.PLAY, size = 12.dp, tint = Color.White)
        item.duration?.let {
            Text(it.toClockTime(locale), color = Color.White, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun RemovalDate(expires: Instant, modifier: Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    val format = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    val zone by rememberSystemZone()
    Text(
        stringResource(R.string.removed_on, expires.atZone(zone).format(format)),
        modifier.padding(5.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(scrim)
            .padding(horizontal = 5.dp, vertical = 3.dp),
        color = Color.White,
        style = MaterialTheme.typography.labelSmall,
    )
}

@Composable
private fun SelectionMark(selected: Boolean, modifier: Modifier) {
    Box(
        modifier.padding(7.dp).size(24.dp).clip(CircleShape)
            .background(if (selected) MaterialTheme.colorScheme.primary else scrim),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) AppIconImage(AppIcon.CHECK, size = 16.dp, tint = MaterialTheme.colorScheme.onPrimary)
    }
}
