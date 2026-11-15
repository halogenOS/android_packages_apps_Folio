// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

use crate::audio::mixer::LaneError;
use crate::audio::samples::SampleError;
use crate::audio::time_stretch::StretchError;

include!(concat!(env!("OUT_DIR"), "/failure.rs"));

impl From<LaneError> for Failure {
    fn from(error: LaneError) -> Self {
        match error {
            LaneError::Unknown => Self::UnknownLane,
            LaneError::Original => Self::OriginalLane,
        }
    }
}

impl From<SampleError> for Failure {
    fn from(error: SampleError) -> Self {
        match error {
            SampleError::NonFinite => Self::NonFiniteSample,
        }
    }
}

impl From<StretchError> for Failure {
    fn from(error: StretchError) -> Self {
        match error {
            StretchError::SampleRateOutOfRange => Self::SampleRateOutOfRange,
            StretchError::StartOutOfRange | StretchError::OutputTooLong => Self::CountOutOfRange,
        }
    }
}
