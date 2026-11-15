// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

use super::format::ChannelCount;

include!(concat!(env!("OUT_DIR"), "/speaker.rs"));

const FRONT_LOUDNESS_WEIGHT: f64 = 1.0;
const SURROUND_LOUDNESS_WEIGHT: f64 = 1.41;
const EXCLUDED_LOUDNESS_WEIGHT: f64 = 0.0;

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Side {
    Left,
    Right,
    Centre,
    LowFrequency,
}

impl Speaker {
    pub const fn side(self) -> Side {
        match self {
            Self::FrontLeft | Self::BackLeft | Self::FrontLeftOfCenter | Self::SideLeft => Side::Left,
            Self::FrontRight | Self::BackRight | Self::FrontRightOfCenter | Self::SideRight => Side::Right,
            Self::FrontCenter | Self::BackCenter => Side::Centre,
            Self::LowFrequency => Side::LowFrequency,
        }
    }

    pub const fn loudness_weight(self) -> f64 {
        match self {
            Self::FrontLeft
            | Self::FrontRight
            | Self::FrontCenter
            | Self::FrontLeftOfCenter
            | Self::FrontRightOfCenter => FRONT_LOUDNESS_WEIGHT,
            Self::BackLeft | Self::BackRight | Self::BackCenter | Self::SideLeft | Self::SideRight => {
                SURROUND_LOUDNESS_WEIGHT
            }
            Self::LowFrequency => EXCLUDED_LOUDNESS_WEIGHT,
        }
    }
}

pub struct ChannelLayout {
    speakers: Box<[Speaker]>,
    channels: ChannelCount,
}

impl ChannelLayout {
    pub fn new(speakers: Box<[Speaker]>) -> Option<Self> {
        let channels = ChannelCount::of(u16::try_from(speakers.len()).ok()?)?;
        Some(Self { speakers, channels })
    }

    pub const fn speakers(&self) -> &[Speaker] {
        &self.speakers
    }

    pub const fn channels(&self) -> ChannelCount {
        self.channels
    }
}
