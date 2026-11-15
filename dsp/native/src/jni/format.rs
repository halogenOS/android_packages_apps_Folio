// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

use super::{Buffer, Env, Failure};
use crate::audio::format::{ChannelCount, SampleRate};
use crate::audio::speaker::{ChannelLayout, Speaker};

impl TryFrom<i32> for SampleRate {
    type Error = Failure;

    fn try_from(hertz: i32) -> Result<Self, Failure> {
        u32::try_from(hertz).ok().and_then(Self::of).ok_or(Failure::SampleRateOutOfRange)
    }
}

impl TryFrom<i32> for ChannelCount {
    type Error = Failure;

    fn try_from(channels: i32) -> Result<Self, Failure> {
        u16::try_from(channels).ok().and_then(Self::of).ok_or(Failure::ChannelCountOutOfRange)
    }
}

impl Env {
    pub fn layout(&self, speakers: Buffer) -> Result<ChannelLayout, Failure> {
        let codes = self.elements::<i32>(speakers)?;
        let speakers = codes.iter().map(|&code| Speaker::of(code).ok_or(Failure::UnknownSpeaker));
        ChannelLayout::new(speakers.collect::<Result<_, _>>()?).ok_or(Failure::ChannelCountOutOfRange)
    }
}
