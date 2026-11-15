// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

use super::format::SampleRate;
use std::num::NonZeroU64;
use std::time::Duration;

#[derive(Clone, Copy)]
pub struct SourceClock {
    sample_rate: u32,
    window_us: NonZeroU64,
}

impl SourceClock {
    pub fn new(sample_rate: SampleRate, window_us: NonZeroU64) -> Self {
        Self { sample_rate: sample_rate.hertz(), window_us }
    }

    pub fn window_of(self, start_us: i64, frame: usize) -> Option<usize> {
        let frame = u64::try_from(frame).ok()?;
        let rate = u64::from(self.sample_rate);
        let offset = Duration::from_secs(frame / rate) + Duration::from_secs(frame % rate) / self.sample_rate;
        let offset_us = i128::try_from(offset.as_micros()).ok()?;
        usize::try_from((i128::from(start_us) + offset_us) / i128::from(self.window_us.get())).ok()
    }
}

#[cfg(test)]
mod tests {
    use super::SourceClock;
    use crate::golden;
    use std::num::NonZeroU64;

    fn clock(sample_rate: u32, window_us: u64) -> SourceClock {
        SourceClock::new(golden::rate(sample_rate), NonZeroU64::new(window_us).unwrap())
    }

    #[test]
    fn frames_fall_into_the_window_of_their_source_time() {
        let clock = clock(48_000, 10_000);
        assert_eq!(clock.window_of(0, 479), Some(0));
        assert_eq!(clock.window_of(0, 480), Some(1));
        assert_eq!(clock.window_of(25_000, 0), Some(2));
    }

    #[test]
    fn frames_before_the_source_start_have_no_window() {
        assert_eq!(clock(1_000, 50_000).window_of(-60_000, 5), None);
    }
}
