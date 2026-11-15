// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.render

import android.content.Context
import android.net.Uri
import org.halogenos.apps.folio.engine.export.progress.ExportMeter
import org.halogenos.apps.folio.media.decode.CodecBudget
import org.halogenos.apps.folio.media.encode.DeviceEncoders
import org.halogenos.apps.folio.media.transport.GlExport

internal class ExportCodecServices(val budget: CodecBudget, val encoders: DeviceEncoders, val gl: GlExport)

internal class ExportTrackContext(
    val context: Context,
    val source: Uri,
    val codecs: ExportCodecServices,
    val meter: ExportMeter,
)
