// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

attribute vec2 corner;
varying highp vec2 coordinate;

void main() {
    coordinate = (textureTransform * vec4(corner * 0.5 + 0.5, 0.0, 1.0)).xy;
    gl_Position = vec4(corner, 0.0, 1.0);
}
