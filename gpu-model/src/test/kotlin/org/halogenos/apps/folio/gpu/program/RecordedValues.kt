// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu.program

private class RecordedValue : UniformWriter {
    var value: Any? = null

    override fun bool(value: Boolean) {
        this.value = value
    }

    override fun choice(value: Enum<*>) {
        this.value = value
    }

    override fun int(value: Int) {
        this.value = value
    }

    override fun float(value: Float) {
        this.value = value
    }

    override fun vec2(value: Vec2) {
        this.value = value
    }

    override fun vec3(value: Vec3) {
        this.value = value
    }

    override fun vec4(value: Vec4) {
        this.value = value
    }

    override fun mat3(value: Mat3) {
        this.value = value
    }
}

fun ParameterValues.byName(): Map<String, Any?> =
    bound.associate { bound -> bound.parameter.name to RecordedValue().also(bound::write).value }
