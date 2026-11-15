// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.ui.extensions.androidx.compose.ui.text

import androidx.compose.ui.text.TextStyle

private const val TABULAR_FIGURES = "tnum"

fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = TABULAR_FIGURES)
