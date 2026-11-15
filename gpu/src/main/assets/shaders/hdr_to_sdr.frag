// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

out vec4 color;

const float ST2084_M1 = 0.1593017578125;
const float ST2084_M2 = 78.84375;
const float ST2084_C1 = 0.8359375;
const float ST2084_C2 = 18.8515625;
const float ST2084_C3 = 18.6875;
const float HLG_A = 0.17883277;
const float HLG_B = 0.28466892;
const float HLG_C = 0.55991073;
const float BT2100_PQ_PEAK_OVER_SDR_WHITE = 100.0;
const float BT2100_HLG_PEAK_OVER_SDR_WHITE = 10.0;
const mat3 BT2020_TO_BT709 = mat3(
    1.660491, -0.124550, -0.018151,
    -0.587641, 1.132900, -0.100579,
    -0.072850, -0.008349, 1.118730);
const vec3 BT709_LUMINANCE = vec3(0.2126, 0.7152, 0.0722);

vec3 pqToLinear(vec3 encoded) {
    vec3 n = pow(encoded, vec3(1.0 / ST2084_M2));
    vec3 numerator = max(n - ST2084_C1, 0.0);
    vec3 denominator = ST2084_C2 - ST2084_C3 * n;
    return pow(numerator / denominator, vec3(1.0 / ST2084_M1));
}

float hlgToLinear(float encoded) {
    if (encoded <= 0.5) return encoded * encoded / 3.0;
    return (exp((encoded - HLG_C) / HLG_A) + HLG_B) / 12.0;
}

vec3 hlgToLinear(vec3 encoded) {
    return vec3(hlgToLinear(encoded.r), hlgToLinear(encoded.g), hlgToLinear(encoded.b));
}

vec3 sdrTransfer(vec3 linear) {
    vec3 low = linear * 12.92;
    vec3 high = 1.055 * pow(linear, vec3(1.0 / 2.4)) - 0.055;
    return mix(high, low, lessThanEqual(linear, vec3(0.0031308)));
}

void main() {
    vec3 encoded = clamp(texelFetch(frame, ivec2(gl_FragCoord.xy), 0).rgb, 0.0, 1.0);
    vec3 bt2020 = transfer == COLOR_TRANSFER_HLG
        ? hlgToLinear(encoded) * BT2100_HLG_PEAK_OVER_SDR_WHITE
        : pqToLinear(encoded) * BT2100_PQ_PEAK_OVER_SDR_WHITE;
    vec3 bt709 = max(BT2020_TO_BT709 * bt2020, 0.0);
    float luminance = dot(bt709, BT709_LUMINANCE);
    float mapped = luminance / (1.0 + luminance);
    vec3 toneMapped = luminance > 0.0 ? bt709 * (mapped / luminance) : vec3(0.0);
    color = vec4(sdrTransfer(clamp(toneMapped, 0.0, 1.0)), 1.0);
}
