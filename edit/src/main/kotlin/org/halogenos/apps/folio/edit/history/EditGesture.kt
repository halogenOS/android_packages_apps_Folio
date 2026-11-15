// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.history

interface EditGesture : AutoCloseable {
    fun commit()

    fun cancel()

    override fun close() = cancel()
}
