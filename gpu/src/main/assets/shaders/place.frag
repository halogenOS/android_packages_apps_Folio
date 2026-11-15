// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

out vec4 color;

void main() {
    vec2 sourceSize = vec2(textureSize(frame, 0));
    vec2 scales = targetSize / sourceSize;
    float scale = (mode == CANVAS_MODE_FIT ? min(scales.x, scales.y) : max(scales.x, scales.y)) * zoom;
    vec2 topLeft = (targetSize - sourceSize * scale) * 0.5 + offset * targetSize;
    vec2 source = (gl_FragCoord.xy - topLeft) / scale;
    vec4 backdrop = texture(background, gl_FragCoord.xy / targetSize);
    if (any(lessThan(source, vec2(0.0))) || any(greaterThan(source, sourceSize))) {
        color = backdrop;
    } else {
        vec4 placed = texture(frame, source / sourceSize);
        color = vec4(mix(backdrop.rgb, placed.rgb, placed.a), 1.0);
    }
}
