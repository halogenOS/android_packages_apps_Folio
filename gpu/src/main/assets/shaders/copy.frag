// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

out vec4 color;

void main() {
    ivec2 size = textureSize(frame, 0);
    if (size == ivec2(targetSize)) {
        ivec2 pixel = ivec2(gl_FragCoord.xy);
        color = texelFetch(frame, ivec2(pixel.x, flip ? size.y - 1 - pixel.y : pixel.y), 0);
    } else {
        vec2 place = gl_FragCoord.xy / targetSize;
        color = texture(frame, vec2(place.x, flip ? 1.0 - place.y : place.y));
    }
}
