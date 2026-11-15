// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.render

import android.system.ErrnoException
import android.system.OsConstants
import org.halogenos.apps.folio.core.failure.FailureClass
import org.halogenos.apps.folio.engine.export.plan.ExportFailure

private val STORAGE_FULL_ERRORS = setOf(OsConstants.ENOSPC, OsConstants.EDQUOT)

fun Throwable.withStorageFull(): Throwable = if (foundStorageFull) ExportFailure(FailureClass.STORAGE, this) else this

private val Throwable.foundStorageFull: Boolean
    get() {
        val seen = mutableSetOf<Throwable>()
        return generateSequence(this) { it.cause }.takeWhile(seen::add)
            .any { it is ErrnoException && it.errno in STORAGE_FULL_ERRORS }
    }
