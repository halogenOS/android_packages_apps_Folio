// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.digest

import java.security.MessageDigest
import java.util.HexFormat

fun sha256Digest(): MessageDigest = MessageDigest.getInstance("SHA-256")

fun MessageDigest.digestToHex(): String = HexFormat.of().formatHex(digest())
