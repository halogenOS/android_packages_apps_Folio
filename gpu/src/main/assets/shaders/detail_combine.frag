// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

out vec4 color;

void main() {
    ivec2 position = ivec2(gl_FragCoord.xy);
    vec3 lab = encodedToLab(texelFetch(source, position, 0).rgb);
    float detail = lab.x - unpack24(texelFetch(fine, position, 0).rgb) / LIGHTNESS_SCALE;
    float broadDetail = lab.x - unpack24(texelFetch(broad, position, 0).rgb) / LIGHTNESS_SCALE;
    float denoise = noiseReduction * clamp(1.0 - abs(detail) / 0.08, 0.0, 1.0);
    float adjusted = lab.x - detail * denoise * 0.8 + detail * sharpness * 0.8 + broadDetail * definition * 0.6;
    color = vec4(encodedChannel(clamp(fromLab(adjusted, lab.y, lab.z), 0.0, 1.0)), 1.0);
}
