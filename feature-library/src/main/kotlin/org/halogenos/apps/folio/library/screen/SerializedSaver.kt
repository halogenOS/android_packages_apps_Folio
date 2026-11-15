// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.library.screen

import androidx.compose.runtime.saveable.Saver
import kotlinx.serialization.KSerializer
import org.halogenos.apps.folio.store.saved.restore
import org.halogenos.apps.folio.store.saved.save

fun <T> KSerializer<T>.saver(): Saver<T, String> = Saver(save = { save(it) }, restore = { restore(it) })
