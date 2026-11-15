// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
#[repr(transparent)]
pub struct Argb(u32);

impl Argb {
    pub const TRANSPARENT: Self = Self(0);

    pub const fn from_parts(alpha: u8, [red, green, blue]: [u8; 3]) -> Self {
        Self(u32::from_be_bytes([alpha, red, green, blue]))
    }

    pub const fn alpha(self) -> u8 {
        self.0.to_be_bytes()[0]
    }

    pub const fn rgb(self) -> [u8; 3] {
        let [_, red, green, blue] = self.0.to_be_bytes();
        [red, green, blue]
    }

    #[cfg(test)]
    pub const fn from_bits(bits: u32) -> Self {
        Self(bits)
    }

    #[cfg(test)]
    pub const fn bits(self) -> u32 {
        self.0
    }
}
