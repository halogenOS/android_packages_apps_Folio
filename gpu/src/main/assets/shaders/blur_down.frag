// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

out vec4 color;

void main() {
    vec2 sourceSize = vec2(textureSize(frame, 0));
    vec4 sum = vec4(0.0);
    float weightSum = 0.0;
    for (int y = -2; y <= 2; y++) {
        for (int x = -2; x <= 2; x++) {
            vec2 offset = vec2(x, y) * float(radius) * 0.5;
            float weight = float((3 - abs(x)) * (3 - abs(y)));
            sum += texture(frame, gl_FragCoord.xy / targetSize + offset / sourceSize) * weight;
            weightSum += weight;
        }
    }
    color = sum / weightSum;
}
