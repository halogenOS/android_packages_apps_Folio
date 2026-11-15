// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

out vec4 color;

void main() {
    if (!fromSource) {
        color = background;
        return;
    }
    vec2 sourceSize = vec2(textureSize(frame, 0));
    float scale = max(targetSize.x / sourceSize.x, targetSize.y / sourceSize.y);
    vec2 topLeft = (targetSize - sourceSize * scale) * 0.5;
    vec2 uv = (gl_FragCoord.xy - topLeft) / (sourceSize * scale);
    color = texture(frame, clamp(uv, vec2(0.0), vec2(1.0)));
}
