// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

use super::format::{ChannelCount, SampleRate};
use super::samples::{SampleError, finite};
use super::source_clock::SourceClock;
use std::collections::BTreeMap;
use std::num::NonZeroU64;

#[derive(Clone, Copy, Default)]
struct Window {
    squares: f64,
    samples: f64,
}

impl Window {
    fn mean_square(self) -> f64 {
        if self.samples > 0.0 { self.squares / self.samples } else { 0.0 }
    }
}

pub struct RmsBuilder {
    clock: SourceClock,
    channels: ChannelCount,
    windows: BTreeMap<usize, Window>,
}

impl RmsBuilder {
    pub fn new(sample_rate: SampleRate, channels: ChannelCount, window_us: NonZeroU64) -> Self {
        Self { clock: SourceClock::new(sample_rate, window_us), channels, windows: BTreeMap::new() }
    }

    pub fn channels(&self) -> usize {
        self.channels.get()
    }

    pub fn append(&mut self, samples: &[f32], start_us: i64) -> Result<(), SampleError> {
        for (frame, values) in finite(samples)?.chunks_exact(self.channels()).enumerate() {
            let Some(index) = self.clock.window_of(start_us, frame) else { continue };
            let window = self.windows.entry(index).or_default();
            for value in values {
                window.squares += f64::from(*value) * f64::from(*value);
                window.samples += 1.0;
            }
        }
        Ok(())
    }

    pub fn write(&self, first: usize, output: &mut [f64]) {
        output.fill(0.0);
        for (index, window) in self.windows.range(first..first.saturating_add(output.len())) {
            output[index - first] = window.mean_square();
        }
    }
}

#[cfg(test)]
mod tests {
    use super::RmsBuilder;
    use crate::golden::{self, source_analysis as expected};
    use std::num::NonZeroU64;

    fn builder(sample_rate: u32, channels: u16) -> RmsBuilder {
        RmsBuilder::new(golden::rate(sample_rate), golden::channels(channels), NonZeroU64::new(50_000).unwrap())
    }

    fn means(builder: &RmsBuilder, first: usize, windows: usize) -> Vec<f64> {
        let mut output = vec![f64::NAN; windows];
        builder.write(first, &mut output);
        output
    }

    #[test]
    fn windows_use_source_time_and_stay_silent_between_packets() {
        let mut builder = builder(1_000, 1);
        builder.append(&[[1.0; 25], [0.0; 25]].concat(), 0).unwrap();
        builder.append(&[1.0; 50], 100_000).unwrap();
        assert_eq!(means(&builder, 0, 4), [0.5, 0.0, 1.0, 0.0]);
        assert_eq!(means(&builder, 2, 2), [1.0, 0.0]);
    }

    #[test]
    fn gapped_and_stereo_windows_match_the_prototype() {
        let mut gapped = builder(1_000, 1);
        gapped.append(&golden::noise(43, 120), 0).unwrap();
        gapped.append(&golden::noise(44, 40), 200_000).unwrap();
        golden::assert_close_f64(&means(&gapped, 0, 8), &golden::doubles(&expected::RMS_GAPPED_WITH_DURATION), 1e-15);
        let mut stereo = builder(48_000, 2);
        stereo.append(&golden::noise(45, 10_000), 0).unwrap();
        golden::assert_close_f64(&means(&stereo, 0, 3), &golden::doubles(&expected::RMS_STEREO), 1e-15);
    }

    #[test]
    fn a_timestamp_far_ahead_reserves_one_window() {
        let mut builder = builder(1_000, 1);
        builder.append(&[1.0], i64::MAX / 2).unwrap();
        assert_eq!(builder.windows.len(), 1);
    }
}
