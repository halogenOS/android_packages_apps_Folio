// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.staged

import android.content.Context
import java.io.File

private const val EXPORT_RESULTS = "export-results"

val Context.exportResultsDirectory: File get() = File(cacheDir, EXPORT_RESULTS)
