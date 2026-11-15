// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

out vec4 color;

void main() {
    vec3 source = clamp(texelFetch(frame, ivec2(gl_FragCoord.xy), 0).rgb, 0.0, 1.0);
    color = vec4(pack24(clamp(encodedToLab(source).x, 0.0, 1.0) * LIGHTNESS_SCALE), 1.0);
}
