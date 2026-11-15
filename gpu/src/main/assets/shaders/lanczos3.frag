// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

out vec4 color;

const float PI = 3.14159265358979;
const float LOBES = 3.0;

float lanczos3(float x) {
    if (abs(x) < 1e-6) return 1.0;
    if (abs(x) >= LOBES) return 0.0;
    float angle = PI * x;
    return LOBES * sin(angle) * sin(angle / LOBES) / (angle * angle);
}

void main() {
    ivec2 along = ivec2(axis);
    ivec2 size = textureSize(frame, 0);
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    int edge = size.x * along.x + size.y * along.y - 1;
    float scale = float(edge + 1) / dot(targetSize, axis);
    float stretch = max(scale, 1.0);
    float centre = (float(pixel.x * along.x + pixel.y * along.y) + 0.5) * scale - 0.5;
    ivec2 across = pixel * (ivec2(1) - along);
    vec4 sum = vec4(0.0);
    float total = 0.0;
    for (int i = int(floor(centre - LOBES * stretch)) + 1; float(i) < centre + LOBES * stretch; i++) {
        float weight = lanczos3((float(i) - centre) / stretch);
        sum += weight * texelFetch(frame, across + along * clamp(i, 0, edge), 0);
        total += weight;
    }
    color = sum / total;
}
