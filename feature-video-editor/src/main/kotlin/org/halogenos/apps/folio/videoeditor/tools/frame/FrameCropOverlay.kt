// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.frame

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.tools.frame.FrameModule
import org.halogenos.apps.folio.ui.controls.crop.CropFrame
import org.halogenos.apps.folio.ui.controls.crop.cropDrags
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.tools.ToolHost
import org.halogenos.apps.folio.videoeditor.tools.collectPreviewOperable
import org.halogenos.apps.folio.videoeditor.tools.collectWholeState
import org.halogenos.apps.folio.videoeditor.tools.updateWhole

@Composable
internal fun FrameCropOverlay(host: ToolHost) {
    val geometry = host.collectWholeState(FrameModule)
    val document by host.document.collectAsState()
    val image = remember(document) {
        val content = host.plan(document.uncroppedFrame()).video.geometry.content
        Size(content.width.toFloat(), content.height.toFloat())
    }
    if (!host.collectPreviewOperable()) return
    DisposableEffect(host, image) {
        val drags = Modifier.cropDrags(
            image,
            currentCrop = { host.state(FrameModule, EditScope.Whole).crop },
            currentAspect = { host.state(FrameModule, EditScope.Whole).cropAspect },
            onCrop = { region -> host.updateWhole(FrameModule) { it.withCrop(region) } },
            onGestureStart = host::gesture,
        )
        val claim = host.stage.claimPreviewGestures(drags)
        onDispose(claim::close)
    }
    val description = stringResource(R.string.video_frame_crop_area)
    CropFrame(image, geometry.crop, Modifier.padding(CropInset).semantics { contentDescription = description })
}
