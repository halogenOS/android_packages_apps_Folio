// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

out vec4 color;

void main() {
    vec3 source = sourceFromOutput * vec3(gl_FragCoord.xy, 1.0);
    if (abs(source.z) < 1e-7) {
        color = vec4(0.0);
        return;
    }
    vec2 uv = source.xy / source.z / sourceSize;
    if (any(lessThan(uv, vec2(0.0))) || any(greaterThan(uv, vec2(1.0)))) {
        color = vec4(0.0);
    } else {
        color = texture(frame, uv);
    }
}
