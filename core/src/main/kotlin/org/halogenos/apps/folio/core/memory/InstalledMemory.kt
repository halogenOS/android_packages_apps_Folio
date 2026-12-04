// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.memory

import org.halogenos.apps.folio.core.bytes.ByteSize

data class InstalledMemory(val total: ByteSize, val lowRamDevice: Boolean)
