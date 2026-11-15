// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor.extensions.org.halogenos.apps.folio.edit.geometry

import android.graphics.Matrix
import org.halogenos.apps.folio.edit.geometry.ProjectiveMatrix

fun ProjectiveMatrix.toMatrix(): Matrix = Matrix().apply { setValues(values.map(Double::toFloat).toFloatArray()) }
