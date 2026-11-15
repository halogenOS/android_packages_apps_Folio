// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.logging

import android.util.Log

inline fun <reified R : Any> R.warn(message: String, cause: Throwable? = null) {
    Log.w(R::class.java.declaringTag, message, cause)
}

inline fun <reified R : Any> R.info(message: String, cause: Throwable? = null) {
    Log.i(R::class.java.declaringTag, message, cause)
}

@PublishedApi
internal val Class<*>.declaringTag: String
    get() = generateSequence(this, Class<*>::getEnclosingClass).last().simpleName
