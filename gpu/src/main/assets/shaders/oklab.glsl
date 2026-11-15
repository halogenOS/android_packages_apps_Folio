// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

vec3 linearChannel(vec3 encoded) {
    bvec3 low = lessThanEqual(encoded, vec3(0.04045));
    vec3 below = encoded / 12.92;
    vec3 above = pow((encoded + 0.055) / 1.055, vec3(2.4));
    return mix(above, below, vec3(low));
}

vec3 encodedChannel(vec3 linear) {
    bvec3 low = lessThanEqual(linear, vec3(0.0031308));
    vec3 below = linear * 12.92;
    vec3 above = 1.055 * pow(linear, vec3(1.0 / 2.4)) - 0.055;
    return mix(above, below, vec3(low));
}

vec3 cube(vec3 value) {
    return value * value * value;
}

float cubeRoot(float value) {
    if (value <= 0.0) return 0.0;
    float root = pow(value, 1.0 / 3.0);
    return (2.0 * root + value / (root * root)) / 3.0;
}

vec3 cubeRoots(vec3 value) {
    return vec3(cubeRoot(value.x), cubeRoot(value.y), cubeRoot(value.z));
}

vec3 lmsFromLinear(vec3 rgb) {
    return vec3(
        0.4122214708 * rgb.r + 0.5363325363 * rgb.g + 0.0514459929 * rgb.b,
        0.2119034982 * rgb.r + 0.6806995451 * rgb.g + 0.1073969566 * rgb.b,
        0.0883024619 * rgb.r + 0.2817188376 * rgb.g + 0.6299787005 * rgb.b
    );
}

vec3 labFromLms(vec3 lms) {
    return vec3(
        0.2104542553 * lms.x + 0.7936177850 * lms.y - 0.0040720468 * lms.z,
        1.9779984951 * lms.x - 2.4285922050 * lms.y + 0.4505937099 * lms.z,
        0.0259040371 * lms.x + 0.7827717662 * lms.y - 0.8086757660 * lms.z
    );
}

vec3 encodedToLab(vec3 encoded) {
    return labFromLms(cubeRoots(lmsFromLinear(linearChannel(encoded))));
}

vec3 labToLinear(float lightness, float a, float b, float scale) {
    vec3 lms = cube(vec3(
        lightness + 0.3963377774 * a * scale + 0.2158037573 * b * scale,
        lightness - 0.1055613458 * a * scale - 0.0638541728 * b * scale,
        lightness - 0.0894841775 * a * scale - 1.2914855480 * b * scale
    ));
    return vec3(
        4.0767416621 * lms.x - 3.3077115913 * lms.y + 0.2309699292 * lms.z,
        -1.2684380046 * lms.x + 2.6097574011 * lms.y - 0.3413193965 * lms.z,
        -0.0041960863 * lms.x - 0.7034186147 * lms.y + 1.7076147010 * lms.z
    );
}

bool inGamut(float lightness, float a, float b) {
    vec3 rgb = labToLinear(lightness, a, b, 1.0);
    return all(greaterThanEqual(rgb, vec3(-0.0000001))) && all(lessThanEqual(rgb, vec3(1.0000001)));
}

vec3 fromLab(float lightness, float a, float b) {
    float target = clamp(lightness, 0.0, 1.0);
    if (target <= 0.0) return vec3(0.0);
    if (target >= 1.0) return vec3(1.0);
    float scale = 1.0;
    if (!inGamut(target, a, b)) {
        float lower = 0.0;
        float upper = 1.0;
        for (int iteration = 0; iteration < 12; iteration++) {
            float middle = (lower + upper) / 2.0;
            if (inGamut(target, a * middle, b * middle)) lower = middle;
            else upper = middle;
        }
        scale = lower;
    }
    return labToLinear(target, a, b, scale);
}
