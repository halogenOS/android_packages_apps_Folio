// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

out vec4 color;

void main() {
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    vec4 source = texelFetch(annotations, pixel, 0);
    vec4 destination = texelFetch(frame, pixel, 0);
    color = source + destination * (1.0 - source.a);
}
