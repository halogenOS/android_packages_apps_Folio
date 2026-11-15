// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.drafts

import android.util.AtomicFile
import java.io.FileNotFoundException
import java.io.IOException
import org.halogenos.apps.folio.edit.draft.DecodeFailure

sealed interface StoredRead<out T> {
    data object Missing : StoredRead<Nothing>

    data class Read<T>(val value: T) : StoredRead<T>

    data class Unreadable(val reason: StoredFailure) : StoredRead<Nothing>
}

sealed interface StoredFailure {
    data class Io(val cause: IOException) : StoredFailure

    data class Malformed(val failure: DecodeFailure) : StoredFailure

    data class UnknownVersion(val version: Int) : StoredFailure
}

internal inline fun <T> AtomicFile.readStored(decode: (String) -> StoredRead<T>): StoredRead<T> {
    val text = try {
        readFully().decodeToString()
    } catch (_: FileNotFoundException) {
        return StoredRead.Missing
    } catch (failure: IOException) {
        return StoredRead.Unreadable(StoredFailure.Io(failure))
    }
    return decode(text)
}
