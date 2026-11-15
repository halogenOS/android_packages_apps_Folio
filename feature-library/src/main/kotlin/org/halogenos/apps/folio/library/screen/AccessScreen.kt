// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.library.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.halogenos.apps.folio.core.library.AccessRequest
import org.halogenos.apps.folio.library.R
import org.halogenos.apps.folio.ui.steps.label
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.ui.AppIconImage
import org.halogenos.apps.folio.ui.IconAction
import org.halogenos.apps.folio.ui.ScreenHeader

@Composable
internal fun AccessScreen(title: String, request: AccessRequest, onRequest: () -> Unit, onSettings: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(title) { IconAction(AppIcon.SETTINGS, R.string.settings, onClick = onSettings) }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(
                Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(top = 32.dp),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    Box(
                        Modifier.size(64.dp)
                            .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(20.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        AppIconImage(
                            AppIcon.TIMELINE,
                            size = 32.dp,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Text(stringResource(R.string.permission_title), style = MaterialTheme.typography.headlineSmall)
                    Button(onClick = onRequest, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(request.label))
                    }
                }
            }
        }
    }
}
