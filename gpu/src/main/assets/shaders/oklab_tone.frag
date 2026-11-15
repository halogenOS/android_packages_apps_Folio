// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

out vec4 color;

void main() {
    vec4 source = texelFetch(frame, ivec2(gl_FragCoord.xy), 0);
    vec3 lab = encodedToLab(source.rgb);
    float original = lab.x;

    float light = original * exp2(exposure * 2.0 / 3.0);
    float shadowWeight = pow(1.0 - original, 3.0);
    float highlightWeight = pow(original, 3.0);
    light += shadows * 0.32 * shadowWeight + highlights * 0.28 * highlightWeight;
    light += brilliance * (0.2 * shadowWeight - 0.12 * highlightWeight);
    light = 0.5 + (light - 0.5) * (1.0 + contrast * 0.65);
    light -= blackPoint * 0.25 * pow(1.0 - original, 4.0);
    light += brightness;

    vec2 position = gl_FragCoord.xy / targetSize * 2.0 - 1.0;
    float edge = clamp((dot(position, position) - 0.15) / 1.85, 0.0, 1.0);
    light -= vignette * edge * edge * 0.4;

    float chroma = length(lab.yz);
    float scale = (1.0 + saturation) * (1.0 + vibrance * (1.0 - clamp(chroma / 0.3, 0.0, 1.0)));
    float a = lab.y * scale + tint * 0.035 * (0.2 + original * 0.8);
    float b = lab.z * scale + warmth * 0.045 * (0.2 + original * 0.8);
    if (filterStyle == FILTER_STYLE_VIVID) {
        light = mix(light, 0.5 + (light - 0.5) * 1.15, filterStrength);
        a *= 1.0 + 0.3 * filterStrength;
        b *= 1.0 + 0.3 * filterStrength;
    } else if (filterStyle == FILTER_STYLE_WARM) {
        b += 0.035 * filterStrength;
    } else if (filterStyle == FILTER_STYLE_COOL) {
        b -= 0.035 * filterStrength;
    } else if (filterStyle == FILTER_STYLE_MONOCHROME) {
        a *= 1.0 - filterStrength;
        b *= 1.0 - filterStrength;
    } else if (filterStyle == FILTER_STYLE_FADED) {
        light = mix(light, 0.15 + light * 0.75, filterStrength);
        a *= 1.0 - 0.35 * filterStrength;
        b *= 1.0 - 0.35 * filterStrength;
    }
    vec3 toned = light == original && a == lab.y && b == lab.z
        ? source.rgb
        : encodedChannel(clamp(fromLab(light, a, b), 0.0, 1.0));
    color = vec4(toned * gain, source.a);
}
