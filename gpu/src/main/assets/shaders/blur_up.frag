// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

out vec4 color;

void main() {
    vec2 sourceSize = vec2(textureSize(frame, 0));
    vec4 sum = vec4(0.0);
    float weightSum = 0.0;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            vec2 offset = vec2(x, y) * float(radius);
            float weight = float((2 - abs(x)) * (2 - abs(y)));
            sum += texture(frame, gl_FragCoord.xy / targetSize + offset / sourceSize) * weight;
            weightSum += weight;
        }
    }
    color = sum / weightSum;
}
