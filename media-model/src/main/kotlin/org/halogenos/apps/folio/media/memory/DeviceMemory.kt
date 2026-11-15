// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.memory

interface DeviceMemory<T> {
    suspend fun load(): List<T>

    suspend fun save(entries: List<T>)
}
