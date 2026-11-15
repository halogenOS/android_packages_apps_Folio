// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.encode

fun <T> List<T>.hardwareFirst(hardware: (T) -> Boolean): List<T> =
    partition(hardware).let { (accelerated, software) -> accelerated + software }
