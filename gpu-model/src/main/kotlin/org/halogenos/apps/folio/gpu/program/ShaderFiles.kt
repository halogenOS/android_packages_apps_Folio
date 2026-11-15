// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.program

enum class ShadingLanguage(val version: String, val precision: List<String>) {
    ES_100("#version 100", listOf("precision highp float;")),
    ES_300("#version 300 es", listOf("precision highp float;", "precision highp int;")),
}

enum class VertexShader(val file: String, val language: ShadingLanguage) {
    QUAD("quad.vert", ShadingLanguage.ES_300),
    EXTERNAL_QUAD("external_quad.vert", ShadingLanguage.ES_100),
}

enum class ShaderInclude(val file: String) {
    OKLAB("oklab.glsl"),
    LIGHTNESS_SUM("lightness_sum.glsl"),
}
