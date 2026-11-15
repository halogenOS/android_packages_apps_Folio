// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.reads

import android.graphics.ImageDecoder
import java.io.FileNotFoundException
import java.io.IOException
import org.halogenos.apps.folio.logging.warn

sealed interface MediaRead<out T> {
    data class Read<out T>(val value: T) : MediaRead<T>

    sealed interface Failure : MediaRead<Nothing>

    data object Missing : Failure

    data class Denied(val cause: SecurityException) : Failure

    data class Unsupported(val cause: IOException) : Failure

    data class Failed(val cause: IOException) : Failure
}

fun <T> MediaRead<T>.orNull(): T? = (this as? MediaRead.Read<T>)?.value

inline fun <T, U> MediaRead<T>.map(transform: (T) -> U): MediaRead<U> = when (this) {
    is MediaRead.Read -> MediaRead.Read(transform(value))
    is MediaRead.Failure -> this
}

internal class UnsupportedContent(message: String, cause: Throwable? = null) : IOException(message, cause)

internal inline fun <reified R : Any, T : Any> R.readMedia(read: () -> T?): MediaRead<T> =
    try {
        read()?.let { MediaRead.Read(it) } ?: MediaRead.Missing
    } catch (_: FileNotFoundException) {
        MediaRead.Missing
    } catch (exception: ImageDecoder.DecodeException) {
        MediaRead.Unsupported(logged(exception))
    } catch (exception: UnsupportedContent) {
        MediaRead.Unsupported(logged(exception))
    } catch (exception: IOException) {
        MediaRead.Failed(logged(exception))
    } catch (exception: SecurityException) {
        MediaRead.Denied(logged(exception))
    }

internal inline fun <reified R : Any, E : Exception> R.logged(exception: E): E {
    warn("A media file could not be read", exception)
    return exception
}
