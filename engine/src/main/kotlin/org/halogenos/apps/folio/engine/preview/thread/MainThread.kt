// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.thread

import android.os.Looper

internal fun checkMainThread() = check(Looper.getMainLooper().isCurrentThread) { "This runs on the main thread only" }
