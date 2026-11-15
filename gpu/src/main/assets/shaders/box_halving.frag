// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

out vec4 color;

void main() {
    ivec2 sourceSize = textureSize(frame, 0);
    ivec2 target = ivec2(gl_FragCoord.xy);
    ivec2 halved = ivec2(greaterThan(sourceSize, ivec2(targetSize)));
    ivec2 first = clamp(target * (halved + 1), ivec2(0), sourceSize - 1);
    ivec2 second = clamp(target * (halved + 1) + halved, ivec2(0), sourceSize - 1);
    color = 0.25 * (
        texelFetch(frame, first, 0) +
        texelFetch(frame, ivec2(second.x, first.y), 0) +
        texelFetch(frame, ivec2(first.x, second.y), 0) +
        texelFetch(frame, second, 0));
}
