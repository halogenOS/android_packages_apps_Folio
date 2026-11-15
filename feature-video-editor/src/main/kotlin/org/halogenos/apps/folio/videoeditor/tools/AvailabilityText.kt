// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.halogenos.apps.folio.videoeditor.R

@Composable
internal fun Availability.Blocked.text(): String = when (this) {
    is Availability.Unavailable -> blocker.text()
    Availability.Restricted -> stringResource(R.string.video_save_tools_restricted)
}
