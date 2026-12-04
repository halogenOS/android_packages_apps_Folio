// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode.plan

class CandidateTrial<C>(
    private val candidates: List<C>,
    private val rejects: (Exception) -> Boolean,
    private val exhausted: (rejections: List<Exception>) -> Exception,
) {
    suspend fun <T> firstUsable(attempt: suspend (C) -> T): T {
        val rejections = mutableListOf<Exception>()
        for (candidate in candidates) {
            try {
                return attempt(candidate)
            } catch (failure: Exception) {
                if (!rejects(failure)) throw failure
                rejections += failure
            }
        }
        throw exhausted(rejections).apply { rejections.forEach(::addSuppressed) }
    }
}
