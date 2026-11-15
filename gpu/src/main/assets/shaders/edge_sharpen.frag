// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

out vec4 color;

void main() {
    ivec2 position = ivec2(gl_FragCoord.xy);
    ivec2 size = textureSize(frame, 0);
    vec4 centre = texelFetch(frame, position, 0);
    vec3 lowest = centre.rgb;
    vec3 highest = centre.rgb;
    vec2 gradient = vec2(0.0);
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            ivec2 neighbour = clamp(position + ivec2(x, y), ivec2(0), size - 1);
            vec3 texel = texelFetch(frame, neighbour, 0).rgb;
            lowest = min(lowest, texel);
            highest = max(highest, texel);
            vec2 sobel = vec2(x * (2 - abs(y)), y * (2 - abs(x)));
            gradient += sobel * unpack24(texelFetch(lightness, neighbour, 0).rgb);
        }
    }
    float steepness = length(gradient);
    vec2 across = steepness > 0.0 ? gradient / steepness : vec2(0.0);
    vec2 reach = across * sourcePixel / vec2(size);
    vec2 place = gl_FragCoord.xy / vec2(size);
    vec3 acrossMean = (texture(frame, place + reach).rgb + texture(frame, place - reach).rgb) / 2.0;
    vec3 sharpened = centre.rgb + amount * (centre.rgb - acrossMean);
    color = vec4(clamp(sharpened, lowest, highest), centre.a);
}
