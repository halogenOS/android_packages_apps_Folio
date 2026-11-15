// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class AppIcon(@param:DrawableRes val drawable: Int) {
    BACK(R.drawable.icon_back),
    CLOSE(R.drawable.icon_close),
    TIMELINE(R.drawable.icon_timeline),
    SEARCH(R.drawable.icon_search),
    COLLECTIONS(R.drawable.icon_collections),
    FILTER(R.drawable.icon_filter),
    DENSITY(R.drawable.icon_density),
    SETTINGS(R.drawable.icon_settings),
    SHARE(R.drawable.icon_share),
    FAVORITE(R.drawable.icon_favorite),
    TRASH(R.drawable.icon_trash),
    RESTORE(R.drawable.icon_restore),
    CHECK(R.drawable.icon_check),
    PLAY(R.drawable.icon_play),
    PAUSE(R.drawable.icon_pause),
    SKIP_BACK(R.drawable.icon_skip_back),
    SKIP_FORWARD(R.drawable.icon_skip_forward),
    INFO(R.drawable.icon_info),
    MORE(R.drawable.icon_more),
    PREVIOUS(R.drawable.icon_previous),
    NEXT(R.drawable.icon_next),
    EDIT(R.drawable.icon_edit),
    UNDO(R.drawable.icon_undo),
    REDO(R.drawable.icon_redo),
    COMPARE(R.drawable.icon_compare),
    AUTO(R.drawable.icon_auto),
    ROTATE(R.drawable.icon_rotate),
    FLIP_HORIZONTAL(R.drawable.icon_flip_horizontal),
    FLIP_VERTICAL(R.drawable.icon_flip_vertical),
    CROP(R.drawable.icon_crop),
    PALETTE(R.drawable.icon_palette),
    LOCK(R.drawable.icon_lock),
    VOLUME(R.drawable.icon_volume),
    MUTED(R.drawable.icon_muted),
    FADE_IN(R.drawable.icon_fade_in),
    FADE_OUT(R.drawable.icon_fade_out),
    AUDIO(R.drawable.icon_audio),
}

@Composable
fun AppIconImage(
    icon: AppIcon,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    tint: Color = LocalContentColor.current,
) {
    Icon(
        painterResource(icon.drawable),
        contentDescription = null,
        modifier = modifier.size(size),
        tint = tint,
    )
}
