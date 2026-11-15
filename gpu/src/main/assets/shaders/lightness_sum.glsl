// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

const int LIGHTNESS_TILE = 32;
const float LIGHTNESS_SCALE = 10000.0;

vec3 pack24(float value) {
    float integer = floor(value + 0.5);
    float high = floor(integer / 65536.0);
    float middle = floor((integer - high * 65536.0) / 256.0);
    float low = integer - high * 65536.0 - middle * 256.0;
    return vec3(low, middle, high) / 255.0;
}

float unpack24(vec3 texel) {
    vec3 bytes = floor(texel * 255.0 + 0.5);
    return bytes.r + bytes.g * 256.0 + bytes.b * 65536.0;
}
