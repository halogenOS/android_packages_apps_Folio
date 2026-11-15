// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.library.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.halogenos.apps.folio.core.library.AccessRequest
import org.halogenos.apps.folio.library.R
import org.halogenos.apps.folio.ui.steps.label
import org.halogenos.apps.folio.store.settings.SettingsStore
import org.halogenos.apps.folio.store.settings.SkipInterval
import org.halogenos.apps.folio.store.settings.ThemeMode
import org.halogenos.apps.folio.ui.HeaderNavigation
import org.halogenos.apps.folio.ui.ScreenHeader
import org.halogenos.apps.folio.ui.R as UiR

private val ThemeMode.label: Int
    get() = when (this) {
        ThemeMode.SYSTEM -> R.string.theme_system
        ThemeMode.LIGHT -> R.string.theme_light
        ThemeMode.DARK -> R.string.theme_dark
    }

@Composable
private fun SkipInterval.label(): String = pluralStringResource(R.plurals.seconds, seconds, seconds)

private enum class SettingsDialog {
    THEME,
    SKIP_INTERVAL,
    LICENSES,
}

@Composable
fun SettingsScreen(
    settings: SettingsStore,
    accessRequest: AccessRequest,
    onRequestAccess: () -> Unit,
    licenseTexts: suspend () -> List<String>,
    onBack: () -> Unit,
) {
    val appearance by settings.appearance.collectAsStateWithLifecycle()
    val viewer by settings.viewer.collectAsStateWithLifecycle()
    var dialog by rememberSaveable { mutableStateOf<SettingsDialog?>(null) }
    val context = LocalContext.current
    val version = remember(context) { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
    Column {
        ScreenHeader(stringResource(R.string.settings), HeaderNavigation.back(onBack))
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp)) {
            SectionLabel(R.string.appearance)
            SettingAction(R.string.theme, stringResource(appearance.theme.label)) { dialog = SettingsDialog.THEME }
            SettingToggle(R.string.edge_navigation, viewer.edgeNavigation) {
                settings.update(viewer.copy(edgeNavigation = it))
            }
            HorizontalDivider(Modifier.padding(vertical = 16.dp))
            SectionLabel(R.string.video_playback)
            SettingToggle(R.string.remember_position, viewer.rememberPosition) {
                settings.update(viewer.copy(rememberPosition = it))
            }
            SettingToggle(R.string.skip_controls, viewer.skipControls) {
                settings.update(viewer.copy(skipControls = it))
            }
            SettingAction(R.string.skip_interval, viewer.skipInterval.label()) { dialog = SettingsDialog.SKIP_INTERVAL }
            HorizontalDivider(Modifier.padding(vertical = 16.dp))
            SectionLabel(R.string.storage_access)
            SettingAction(accessRequest.label, null, onRequestAccess)
            HorizontalDivider(Modifier.padding(vertical = 16.dp))
            SectionLabel(R.string.about)
            SettingAction(R.string.version, version.orEmpty())
            SettingAction(R.string.licenses, null) { dialog = SettingsDialog.LICENSES }
        }
    }
    when (dialog) {
        SettingsDialog.THEME -> ChoiceDialog(
            title = R.string.theme,
            options = ThemeMode.entries,
            selected = appearance.theme,
            label = { stringResource(it.label) },
            onDismiss = { dialog = null },
        ) {
            settings.update(appearance.copy(theme = it))
            dialog = null
        }
        SettingsDialog.SKIP_INTERVAL -> ChoiceDialog(
            title = R.string.skip_interval,
            options = SkipInterval.entries,
            selected = viewer.skipInterval,
            label = { it.label() },
            onDismiss = { dialog = null },
        ) {
            settings.update(viewer.copy(skipInterval = it))
            dialog = null
        }
        SettingsDialog.LICENSES -> LicenseDialog(licenseTexts) { dialog = null }
        null -> Unit
    }
}

@Composable
private fun SectionLabel(@StringRes label: Int) {
    Text(
        stringResource(label),
        Modifier.padding(bottom = 8.dp),
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.titleSmall,
    )
}

@Composable
private fun SettingAction(@StringRes label: Int, detail: String?, onClick: (() -> Unit)? = null) {
    val clickable = onClick?.let { Modifier.clickable(role = Role.Button, onClick = it) } ?: Modifier
    Column(Modifier.fillMaxWidth().then(clickable).padding(vertical = 14.dp)) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
        detail?.takeIf { it.isNotEmpty() }?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SettingToggle(@StringRes label: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked, onCheckedChange = null)
    }
}

@Composable
private fun <T> ChoiceDialog(
    @StringRes title: Int,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onDismiss: () -> Unit,
    onChoose: (T) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = {
            Column {
                options.forEach { option ->
                    Row(
                        Modifier.fillMaxWidth()
                            .selectable(option == selected, role = Role.RadioButton) { onChoose(option) }
                            .semantics(mergeDescendants = true) {}
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(option == selected, onClick = null)
                        Text(label(option), Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.cancel)) } },
    )
}

@Composable
private fun LicenseDialog(licenseTexts: suspend () -> List<String>, onDismiss: () -> Unit) {
    val texts by produceState<List<String>?>(null, licenseTexts) { value = licenseTexts() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.licenses)) },
        text = {
            texts?.let { shown ->
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    shown.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.close)) } },
    )
}
