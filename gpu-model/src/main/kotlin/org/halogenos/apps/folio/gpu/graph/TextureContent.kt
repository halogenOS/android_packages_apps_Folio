// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.graph

import org.halogenos.apps.folio.edit.markup.MarkupAnnotation

interface TextureContent

data class AnnotationLayer(val annotations: List<MarkupAnnotation>) : TextureContent
