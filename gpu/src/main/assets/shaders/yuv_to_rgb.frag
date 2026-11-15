// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

out vec4 color;

#define CHROMA(at) vec2(texelFetch(blueDifference, at, 0).r, texelFetch(redDifference, at, 0).r)

void main() {
    ivec2 shown = ivec2(gl_FragCoord.xy);
    ivec2 size = textureSize(luma, 0);
    ivec2 pixel = shown;
    if (quarterTurns == 1) {
        pixel = ivec2(shown.y, size.y - 1 - shown.x);
    } else if (quarterTurns == 2) {
        pixel = size - 1 - shown;
    } else if (quarterTurns == 3) {
        pixel = ivec2(size.x - 1 - shown.y, shown.x);
    }
    ivec2 last = textureSize(blueDifference, 0) - 1;
    vec2 place = max(vec2(float(pixel.x) * 0.5, float(pixel.y) * 0.5 - 0.25), 0.0);
    ivec2 near = ivec2(place);
    ivec2 far = min(near + 1, last);
    vec2 weight = place - vec2(near);
    vec2 chroma = mix(
        mix(CHROMA(near), CHROMA(ivec2(far.x, near.y)), weight.x),
        mix(CHROMA(ivec2(near.x, far.y)), CHROMA(far), weight.x),
        weight.y);
    color = vec4(conversion * (vec3(texelFetch(luma, pixel, 0).r, chroma) - offset), 1.0);
}
