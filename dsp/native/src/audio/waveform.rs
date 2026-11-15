// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

use super::format::{ChannelCount, SampleRate};
use super::samples::SampleError;
use super::source_clock::SourceClock;
use crate::numeric::round_half_up;
use std::collections::BTreeMap;
use std::num::NonZeroU64;

const FULL_SCALE: f32 = 32_768.0;
const VALUES_PER_PEAK: usize = 2;

#[derive(Clone, Copy)]
struct Peak {
    minimum: i16,
    maximum: i16,
}

impl Peak {
    const UNTOUCHED: Self = Self { minimum: i16::MAX, maximum: i16::MIN };

    const fn include(self, value: i16) -> Self {
        Self {
            minimum: if value < self.minimum { value } else { self.minimum },
            maximum: if value > self.maximum { value } else { self.maximum },
        }
    }

    const fn range(self) -> [i16; VALUES_PER_PEAK] {
        if self.minimum > self.maximum { [0, 0] } else { [self.minimum, self.maximum] }
    }
}

pub struct WaveformBuilder {
    clock: SourceClock,
    channels: ChannelCount,
    windows: BTreeMap<usize, Box<[Peak]>>,
}

impl WaveformBuilder {
    pub fn new(sample_rate: SampleRate, channels: ChannelCount, window_us: NonZeroU64) -> Self {
        Self { clock: SourceClock::new(sample_rate, window_us), channels, windows: BTreeMap::new() }
    }

    pub fn channels(&self) -> usize {
        self.channels.get()
    }

    pub fn append(&mut self, samples: &[f32], start_us: i64) -> Result<(), SampleError> {
        let quantized: Vec<i16> =
            samples.iter().map(|sample| quantize(*sample)).collect::<Option<_>>().ok_or(SampleError::NonFinite)?;
        let channels = self.channels();
        for (frame, values) in quantized.chunks_exact(channels).enumerate() {
            let Some(index) = self.clock.window_of(start_us, frame) else { continue };
            let window = self.windows.entry(index).or_insert_with(|| vec![Peak::UNTOUCHED; channels].into());
            for (peak, value) in window.iter_mut().zip(values) {
                *peak = peak.include(*value);
            }
        }
        Ok(())
    }

    pub fn write(&self, first: usize, output: &mut [i16]) {
        output.fill(0);
        let width = self.channels() * VALUES_PER_PEAK;
        for (index, window) in self.windows.range(first..first.saturating_add(output.len() / width)) {
            let slot = &mut output[(index - first) * width..][..width];
            for (pair, peak) in slot.chunks_exact_mut(VALUES_PER_PEAK).zip(window.iter()) {
                pair.copy_from_slice(&peak.range());
            }
        }
    }
}

fn quantize(sample: f32) -> Option<i16> {
    let scaled = round_half_up(f64::from(sample.clamp(-1.0, 1.0) * FULL_SCALE)).filter(|_| sample.is_finite())?;
    i16::try_from(scaled.clamp(i64::from(i16::MIN), i64::from(i16::MAX))).ok()
}

#[cfg(test)]
mod tests {
    use super::WaveformBuilder;
    use crate::audio::samples::SampleError;
    use crate::golden::{self, source_analysis as expected};
    use std::num::NonZeroU64;

    fn builder(channels: u16) -> WaveformBuilder {
        WaveformBuilder::new(golden::rate(48_000), golden::channels(channels), NonZeroU64::new(10_000).unwrap())
    }

    fn ranges(builder: &WaveformBuilder, first: usize, windows: usize) -> Vec<i16> {
        let mut output = vec![-1; windows * builder.channels() * 2];
        builder.write(first, &mut output);
        output
    }

    #[test]
    fn peaks_cover_each_channel_and_ten_millisecond_window() {
        let mut builder = builder(2);
        builder.append(&[-0.5, 0.25, 0.75, -0.25], 0).unwrap();
        builder.append(&[0.5, -0.75, -0.25, 1.0], 10_000).unwrap();
        assert_eq!(ranges(&builder, 0, 2), [-16_384, 24_576, -8_192, 8_192, -8_192, 16_384, -24_576, 32_767]);
        assert_eq!(ranges(&builder, 1, 2), [-8_192, 16_384, -24_576, 32_767, 0, 0, 0, 0]);
    }

    #[test]
    fn gapped_packets_match_the_prototype_with_silent_windows_between() {
        let mut builder = builder(2);
        builder.append(&golden::noise(40, 3_000), 0).unwrap();
        builder.append(&golden::noise(41, 1_400), 40_000).unwrap();
        builder.append(&golden::noise(42, 600), 95_000).unwrap();
        let expected: Vec<i16> =
            expected::GAPPED_STEREO.iter().map(|bits| i16::try_from(bits.cast_signed()).unwrap()).collect();
        assert_eq!(ranges(&builder, 0, expected.len() / 4), expected);
    }

    #[test]
    fn a_non_finite_sample_is_refused() {
        let mut builder = builder(1);
        assert_eq!(builder.append(&[f32::INFINITY], 0), Err(SampleError::NonFinite));
        assert!(builder.windows.is_empty());
    }

    #[test]
    fn a_timestamp_far_ahead_reserves_one_window() {
        let mut builder = builder(1);
        builder.append(&[0.5], i64::MAX / 2).unwrap();
        assert_eq!(builder.windows.len(), 1);
    }
}
