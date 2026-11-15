// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

use std::num::{NonZeroU16, NonZeroU32};

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct SampleRate(NonZeroU32);

impl SampleRate {
    pub fn of(hertz: u32) -> Option<Self> {
        NonZeroU32::new(hertz).map(Self)
    }

    pub const fn hertz(self) -> u32 {
        self.0.get()
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct ChannelCount(NonZeroU16);

impl ChannelCount {
    pub const MONO: Self = Self(NonZeroU16::MIN);

    pub fn of(channels: u16) -> Option<Self> {
        NonZeroU16::new(channels).map(Self)
    }

    pub fn get(self) -> usize {
        usize::from(self.0.get())
    }

    pub fn to_f32(self) -> f32 {
        f32::from(self.0.get())
    }
}
