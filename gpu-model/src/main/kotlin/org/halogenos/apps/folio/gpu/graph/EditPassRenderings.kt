// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.graph

val editPassRenderings: PassRenderings = PassRenderings.of(
    toneMapRendering,
    toneRendering,
    detailRendering,
    geometryRendering,
    canvasRendering,
    overlayRendering,
    boxHalvingRendering,
    lanczosRendering,
    sharperRendering,
)
