// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.markup

import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.gpu.gl.GeneratedTextureKind
import org.halogenos.apps.folio.gpu.gl.RasterDrawer
import org.halogenos.apps.folio.gpu.gl.generatedTexture
import org.halogenos.apps.folio.gpu.graph.AnnotationLayer
import org.halogenos.apps.folio.ui.edit.AnnotationLayout
import org.halogenos.apps.folio.ui.edit.drawAnnotations

val annotationLayerTexture: GeneratedTextureKind<AnnotationLayer> = generatedTexture(
    RasterDrawer { layer -> drawAnnotations(layer.annotations, AnnotationLayout(PixelSize(width, height))) },
)
