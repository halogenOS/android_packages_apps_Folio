// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.ui.controls

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.halogenos.apps.folio.edit.Argb
import org.halogenos.apps.folio.ui.R
import org.halogenos.apps.folio.ui.edit.HEX_COLOR_PREFIX
import org.halogenos.apps.folio.ui.edit.hexColorDigits
import org.halogenos.apps.folio.ui.edit.parseHexColor
import org.halogenos.apps.folio.ui.edit.toHexDigits

private const val PRESETS_PER_ROW = 3
private val presetSize = 48.dp

enum class ColorPreset(@param:StringRes val label: Int, val color: Argb) {
    BLACK(R.string.color_black, Argb(0xff000000.toInt())),
    WHITE(R.string.color_white, Argb(0xffffffff.toInt())),
    RED(R.string.color_red, Argb(0xffff3b30.toInt())),
    YELLOW(R.string.color_yellow, Argb(0xffffcc00.toInt())),
    GREEN(R.string.color_green, Argb(0xff34c759.toInt())),
    BLUE(R.string.color_blue, Argb(0xff007aff.toInt())),
}

@Composable
fun ColorDialog(color: Argb, onApply: (Argb) -> Unit, onClose: () -> Unit) {
    var digits by rememberSaveable { mutableStateOf(color.toHexDigits()) }
    val chosen = parseHexColor(digits)
    AlertDialog(
        onDismissRequest = onClose,
        modifier = Modifier.imePadding(),
        title = { Text(stringResource(R.string.color)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ColorPreset.entries.chunked(PRESETS_PER_ROW).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        row.forEach { preset -> PresetSwatch(preset) { digits = preset.color.toHexDigits() } }
                    }
                }
                OutlinedTextField(
                    digits,
                    onValueChange = { digits = hexColorDigits(it) },
                    singleLine = true,
                    prefix = { Text(HEX_COLOR_PREFIX) },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        keyboardType = KeyboardType.Ascii,
                    ),
                    label = { Text(stringResource(R.string.custom_color)) },
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    chosen?.let(onApply)
                    onClose()
                },
                enabled = chosen != null,
            ) {
                Text(stringResource(R.string.apply))
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun PresetSwatch(preset: ColorPreset, onChoose: () -> Unit) {
    val name = stringResource(preset.label)
    Box(
        Modifier.size(presetSize)
            .clip(CircleShape)
            .background(Color(preset.color.value))
            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
            .clickable(role = Role.Button, onClick = onChoose)
            .semantics { contentDescription = name },
    )
}
