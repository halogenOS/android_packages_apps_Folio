// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.build

enum class Abi(val directory: String, val rustTarget: String) {
    Arm64("arm64-v8a", "aarch64-linux-android"),
    X86_64("x86_64", "x86_64-linux-android"),
    ;

    val cargoLinkerVariable: String get() = "CARGO_TARGET_${rustTarget.uppercase().replace('-', '_')}_LINKER"
}
