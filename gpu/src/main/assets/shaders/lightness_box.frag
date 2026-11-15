// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

out vec4 color;

float rectangleSum(ivec2 first, ivec2 last) {
    ivec2 origin = (first / LIGHTNESS_TILE) * LIGHTNESS_TILE;
    float sum = unpack24(texelFetch(frame, last, 0).rgb);
    if (first.x > origin.x) {
        sum -= unpack24(texelFetch(frame, ivec2(first.x - 1, last.y), 0).rgb);
    }
    if (first.y > origin.y) {
        sum -= unpack24(texelFetch(frame, ivec2(last.x, first.y - 1), 0).rgb);
    }
    if (first.x > origin.x && first.y > origin.y) {
        sum += unpack24(texelFetch(frame, first - 1, 0).rgb);
    }
    return sum;
}

void main() {
    ivec2 centre = ivec2(gl_FragCoord.xy);
    ivec2 first = max(centre - radius, ivec2(0));
    ivec2 last = min(centre + radius, ivec2(targetSize) - 1);
    float total = 0.0;
    for (int tileY = first.y / LIGHTNESS_TILE; tileY <= last.y / LIGHTNESS_TILE; tileY++) {
        for (int tileX = first.x / LIGHTNESS_TILE; tileX <= last.x / LIGHTNESS_TILE; tileX++) {
            ivec2 origin = ivec2(tileX, tileY) * LIGHTNESS_TILE;
            total += rectangleSum(max(first, origin), min(last, origin + (LIGHTNESS_TILE - 1)));
        }
    }
    float count = float((last.x - first.x + 1) * (last.y - first.y + 1));
    color = vec4(pack24(total / count), 1.0);
}
