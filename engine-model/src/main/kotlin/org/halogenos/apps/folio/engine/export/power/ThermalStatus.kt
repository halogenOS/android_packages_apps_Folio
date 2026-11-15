// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.power

import kotlinx.coroutines.flow.Flow

fun interface ThermalStatus {
    fun hot(): Flow<Boolean>
}
