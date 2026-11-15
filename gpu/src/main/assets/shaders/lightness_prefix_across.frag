// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

out vec4 color;

void main() {
    ivec2 centre = ivec2(gl_FragCoord.xy);
    float sum = 0.0;
    int origin = (centre.x / LIGHTNESS_TILE) * LIGHTNESS_TILE;
    for (int x = origin; x <= centre.x; x++) {
        sum += unpack24(texelFetch(frame, ivec2(x, centre.y), 0).rgb);
    }
    color = vec4(pack24(sum), 1.0);
}
