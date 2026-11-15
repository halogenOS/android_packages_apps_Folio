// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.codec

fun <C> openWithOperatingRate(
    create: () -> C,
    configure: C.(operatingRate: Boolean) -> Unit,
    release: C.() -> Unit,
    retried: () -> Unit,
    rejectsConfiguration: (RuntimeException) -> Boolean,
): C {
    fun C.configuredOrRejection(operatingRate: Boolean): RuntimeException? =
        try {
            configure(operatingRate)
            null
        } catch (failure: RuntimeException) {
            release()
            failure.takeIf(rejectsConfiguration) ?: throw failure
        } catch (failure: Throwable) {
            release()
            throw failure
        }

    val hinted = create()
    val rejection = hinted.configuredOrRejection(operatingRate = true) ?: return hinted
    retried()
    try {
        val plain = create()
        plain.configuredOrRejection(operatingRate = false)?.let { throw it }
        return plain
    } catch (failure: Throwable) {
        failure.addSuppressed(rejection)
        throw failure
    }
}
