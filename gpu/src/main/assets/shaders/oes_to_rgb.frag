// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

varying highp vec2 coordinate;

void main() {
    gl_FragColor = vec4(texture2D(frame, coordinate).rgb, 1.0);
}
