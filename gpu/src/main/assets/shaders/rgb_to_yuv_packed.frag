// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

layout(location = 0) out vec4 packedSamples;

void main() {
    ivec2 size = textureSize(frame, 0);
    int lastColumn = size.x - 1;
    ivec2 texel = ivec2(gl_FragCoord.xy);
    vec4 samples = vec4(0.0);
    if (texel.y < size.y) {
        if (texel.x < (size.x + 3) / 4) {
            for (int i = 0; i < 4; i++) {
                int column = min(texel.x * 4 + i, lastColumn);
                samples[i] = (conversion * texelFetch(frame, ivec2(column, texel.y), 0).rgb + offset).x;
            }
        }
    } else {
        int chromaWidth = size.x / 2;
        int chromaTexels = (chromaWidth + 3) / 4;
        int plane = texel.x / chromaTexels;
        if (plane < 2) {
            int row = (texel.y - size.y) * 2;
            for (int i = 0; i < 4; i++) {
                int column = min((texel.x - plane * chromaTexels) * 4 + i, chromaWidth - 1) * 2;
                vec3 rgb = vec3(0.0);
                for (int r = row; r < row + 2; r++) {
                    rgb += texelFetch(frame, ivec2(max(column - 1, 0), r), 0).rgb +
                        2.0 * texelFetch(frame, ivec2(column, r), 0).rgb +
                        texelFetch(frame, ivec2(min(column + 1, lastColumn), r), 0).rgb;
                }
                vec3 yuv = conversion * (rgb / 8.0) + offset;
                samples[i] = plane == 0 ? yuv.y : yuv.z;
            }
        }
    }
    packedSamples = samples;
}
