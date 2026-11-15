// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit

import kotlinx.serialization.json.Json

internal val strictJson = Json {
    encodeDefaults = true
    explicitNulls = true
}
