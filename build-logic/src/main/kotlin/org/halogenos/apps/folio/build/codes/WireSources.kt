// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.build.codes

import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText

private const val KOTLIN_PACKAGE = "org.halogenos.apps.folio.dsp"

enum class Language(val argument: String) {
    Kotlin("kotlin"),
    Rust("rust"),
}

private fun WireDefinition.fileName(language: Language): String =
    when (language) {
        Language.Kotlin -> "${set.name}Codes.kt"
        Language.Rust -> "$snakeName.rs"
    }

private fun WireDefinition.source(language: Language): String =
    when (language) {
        Language.Kotlin -> kotlinSource()
        Language.Rust -> rustSource()
    }

private fun WireDefinition.kotlinSource(): String =
    source {
        line("package $KOTLIN_PACKAGE")
        line()
        when (val form = set.kotlin) {
            is KotlinForm.GeneratedEnum -> block("internal enum class ${form.name}(val code: Int)") {
                values.forEach { line("${it.constantName}(${it.code}),") }
            }
            is KotlinForm.ExtensionOn -> {
                val type = form.type.substringAfterLast('.')
                line("import ${form.type}")
                line()
                line("internal val $type.nativeCode: Int")
                indented {
                    block("get() = when (this)") { values.forEach { line("$type.${it.constantName} -> ${it.code}") } }
                }
            }
        }
    }

private fun WireDefinition.rustSource(): String =
    source {
        line("#[derive(Clone, Copy, Debug, PartialEq, Eq)]")
        block("pub enum ${set.name}") { values.forEach { line("${it.name},") } }
        line()
        block("impl ${set.name}") {
            when (set.rust) {
                RustAccess.Code -> block("pub const fn code(self) -> i32") {
                    block("match self") { values.forEach { line("Self::${it.name} => ${it.code},") } }
                }
                RustAccess.Lookup -> block("pub const fn of(code: i32) -> Option<Self>") {
                    block("match code") {
                        values.forEach { line("${it.code} => Some(Self::${it.name}),") }
                        line("_ => None,")
                    }
                }
                RustAccess.Index -> {
                    line("pub const COUNT: usize = ${values.size};")
                    line()
                    block("pub const fn index(self) -> usize") {
                        block("match self") { values.forEach { line("Self::${it.name} => ${it.code},") } }
                    }
                }
            }
        }
    }

fun writeWireCodes(language: Language, definitions: List<Path>, directory: Path) {
    directory.createDirectories()
    definitions.map(::readWireDefinition).forEach { definition ->
        directory.resolve(definition.fileName(language)).writeText(definition.source(language))
    }
}
