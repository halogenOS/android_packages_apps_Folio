// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.library.details

import android.content.Context
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.Instant
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit
import kotlinx.coroutines.launch
import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.core.media.MediaItem
import org.halogenos.apps.folio.core.media.OpenedContent
import org.halogenos.apps.folio.library.R
import org.halogenos.apps.folio.store.descriptions.DescriptionStore
import org.halogenos.apps.folio.store.details.CameraFacts
import org.halogenos.apps.folio.store.details.PhotoDetails
import org.halogenos.apps.folio.store.details.PhotoDetailsReader
import org.halogenos.apps.folio.ui.R as UiR

private class DetailRow(@param:StringRes val label: Int, val value: String)

@JvmInline
private value class StoredDescription(val text: String?)

@Composable
fun MediaDetailsDialog(
    file: MediaFile,
    reader: PhotoDetailsReader,
    descriptions: DescriptionStore,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val item = file as? MediaItem
    val details by produceState<PhotoDetails?>(null, file, reader) { value = reader.read(file) }
    val stored by produceState<StoredDescription?>(null, item, descriptions) {
        value = item?.let { StoredDescription(descriptions.get(it.key)) }
    }
    var edited by rememberSaveable(file) { mutableStateOf<String?>(null) }
    val rows = remember(file, details, context) { context.fileRows(file) + context.photoRows(details) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(UiR.string.information)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                SelectionContainer {
                    Column {
                        rows.forEach { row ->
                            Text(
                                stringResource(row.label),
                                Modifier.padding(top = 12.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(row.value, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                details.statusText()?.let {
                    Text(stringResource(it), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodySmall)
                }
                stored?.let { description ->
                    OutlinedTextField(
                        value = edited ?: description.text.orEmpty(),
                        onValueChange = { edited = it },
                        modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
                        label = { Text(stringResource(R.string.description)) },
                        maxLines = DESCRIPTION_LINES,
                    )
                }
            }
        },
        confirmButton = {
            val changed = edited?.takeIf(String::isNotBlank)
            TextButton(
                onClick = {
                    scope.launch {
                        item?.let { descriptions.save(it.key, changed) }
                        onDismiss()
                    }
                },
                enabled = item != null && edited != null && changed != stored?.text,
            ) {
                Text(stringResource(R.string.save_description))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.close)) } },
    )
}

private const val DESCRIPTION_LINES = 6

private fun PhotoDetails?.statusText(): Int? = when (this) {
    null -> R.string.details_loading
    is PhotoDetails.Unreadable, is PhotoDetails.Denied, PhotoDetails.Unavailable -> R.string.details_unreadable
    is PhotoDetails.Read -> R.string.no_camera_details.takeIf { camera.isEmpty }
    PhotoDetails.NotAPhoto -> null
}

private fun Context.fileRows(file: MediaFile): List<DetailRow> = listOfNotNull(
    file.name?.let { DetailRow(R.string.file_name, it) },
    file.type?.let { DetailRow(R.string.file_type, it.value) },
    file.bytes?.let { DetailRow(R.string.file_size, Formatter.formatFileSize(this, it)) },
) + when (file) {
    is MediaItem -> libraryRows(file)
    is OpenedContent -> emptyList()
}

private fun Context.libraryRows(item: MediaItem): List<DetailRow> = listOfNotNull(
    (item.relativePath ?: item.album?.name)?.let { DetailRow(R.string.folder, it) },
    item.pixels?.let { DetailRow(R.string.dimensions, getString(R.string.dimensions_value, it.width, it.height)) },
    item.dates.taken?.let { DetailRow(R.string.captured, dateTime(it)) },
    item.dates.modified?.let { DetailRow(R.string.modified, dateTime(it)) },
    item.duration?.let { DetailRow(R.string.duration, DateUtils.formatElapsedTime(it.inWholeSeconds)) },
)

private fun Context.photoRows(details: PhotoDetails?): List<DetailRow> {
    if (details !is PhotoDetails.Read) return emptyList()
    return cameraRows(details.camera) + listOfNotNull(
        details.location?.let {
            DetailRow(R.string.location, getString(R.string.location_value, it.latitude, it.longitude))
        },
        details.description?.let { DetailRow(R.string.embedded_description, it) },
    )
}

private fun Context.cameraRows(camera: CameraFacts): List<DetailRow> = listOfNotNull(
    camera.camera?.let { DetailRow(R.string.camera, it) },
    camera.aperture?.let { DetailRow(R.string.aperture, getString(R.string.aperture_value, it)) },
    camera.exposure?.let { DetailRow(R.string.exposure, exposure(it)) },
    camera.focalLengthMillimeters?.let { DetailRow(R.string.focal_length, getString(R.string.focal_length_value, it)) },
    camera.iso?.let { DetailRow(R.string.iso, it.toString()) },
)

private fun Context.exposure(time: Duration): String =
    if (time < 1.seconds) getString(R.string.exposure_fraction, (1.seconds / time).roundToInt())
    else getString(R.string.exposure_seconds, time.toDouble(DurationUnit.SECONDS))

private fun Context.dateTime(instant: Instant): String = DateUtils.formatDateTime(
    this,
    instant.toEpochMilli(),
    DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_SHOW_TIME,
)
