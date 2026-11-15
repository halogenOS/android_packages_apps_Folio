// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.build.codes

import java.nio.file.Path
import java.util.Properties
import kotlin.io.path.bufferedReader
import kotlin.io.path.nameWithoutExtension

private val upperCamelCase = Regex("[A-Z][A-Za-z0-9]*")
private val wordStart = Regex("(?<=[a-z0-9])(?=[A-Z])")

internal data class WireValue(val name: String, val code: Int) {
    init {
        require(upperCamelCase.matches(name)) { "A wire value is named in upper camel case, not $name" }
    }

    val constantName: String get() = name.replace(wordStart, "_").uppercase()
}

internal class WireDefinition(val set: WireSet, values: List<WireValue>) {
    val values: List<WireValue> = values.sortedBy(WireValue::code)

    init {
        require(values.isNotEmpty()) { "The set $set has no values" }
        require(values.distinctBy(WireValue::code).size == values.size) { "The set $set repeats a code" }
        when (set.rust) {
            RustAccess.Code -> require(values.all { it.code < 0 }) { "The codes of $set are negative" }
            RustAccess.Lookup -> Unit
            RustAccess.Index -> require(this.values.map(WireValue::code) == values.indices.toList()) {
                "The codes of $set count from 0 without gaps"
            }
        }
    }

    val snakeName: String get() = set.name.replace(wordStart, "_").lowercase()
}

internal fun readWireDefinition(file: Path): WireDefinition {
    val set = WireSet.entries.singleOrNull { it.name == file.nameWithoutExtension }
        ?: error("$file names no wire set; the sets are ${WireSet.entries}")
    val properties = Properties().apply { file.bufferedReader().use(::load) }
    return WireDefinition(
        set,
        properties.stringPropertyNames().map { name -> WireValue(name, properties.getProperty(name).toInt()) },
    )
}
