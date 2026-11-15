// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

in vec2 corner;

void main() {
    gl_Position = vec4(corner, 0.0, 1.0);
}
