// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

use super::format::ChannelCount;
use super::history::History;
use super::{Passthrough, Stage};
use crate::numeric::f32_from;
use std::f32::consts::PI;

const HALF_TAPS: usize = 16;
const HALF_TAPS_WIDTH: f32 = 16.0;
const TAP_OFFSETS: std::ops::RangeInclusive<i16> = -15..=16;
const CUTOFF: f32 = 0.47;
const BLACKMAN_A0: f32 = 0.42;
const BLACKMAN_A1: f32 = 0.5;
const BLACKMAN_A2: f32 = 0.08;

type Kernel = [f32; 2 * HALF_TAPS];

#[derive(Clone, Copy, Debug, PartialEq)]
pub struct Ratio {
    step: usize,
    phases: usize,
    phase_count: f32,
    cutoff: f32,
}

impl Ratio {
    pub fn new(input: u32, output: u32) -> Option<Self> {
        let divisor = greatest_common_divisor(input, output);
        let (step, phases) = (input.checked_div(divisor)?, output.checked_div(divisor)?);
        let phase_count = f32_from(phases)?;
        let cutoff = CUTOFF * (phase_count / f32_from(step)?).min(1.0);
        let (step, phases) = (usize::try_from(step).ok()?, usize::try_from(phases).ok()?);
        (step > 0 && phases > 0).then_some(Self { step, phases, phase_count, cutoff })
    }

    const fn is_identity(self) -> bool {
        self.step == self.phases
    }

    fn outputs_before(self, frame: usize) -> Option<usize> {
        let whole_steps = (frame / self.step).checked_mul(self.phases)?;
        whole_steps.checked_add((frame % self.step).checked_mul(self.phases)?.div_ceil(self.step))
    }

    fn source_of(self, output: usize) -> Option<(usize, usize)> {
        let within = (output % self.phases).checked_mul(self.step)?;
        let frame = (output / self.phases).checked_mul(self.step)?.checked_add(within / self.phases)?;
        Some((frame, within % self.phases))
    }

    fn kernels(self) -> Vec<Kernel> {
        std::iter::successors(Some(0.0), |phase| Some(phase + 1.0))
            .take(self.phases)
            .map(|phase| kernel(phase / self.phase_count, self.cutoff))
            .collect()
    }
}

pub fn converter(ratio: Ratio, channels: ChannelCount, start: usize) -> Option<Box<dyn Stage>> {
    Some(if ratio.is_identity() {
        Box::new(Passthrough::new(channels))
    } else {
        Box::new(Resampler::new(ratio, channels, start)?)
    })
}

struct Resampler {
    ratio: Ratio,
    kernels: Vec<Kernel>,
    history: History,
    next_output: usize,
    source_frame: usize,
    phase: usize,
    ended: bool,
}

impl Resampler {
    fn new(ratio: Ratio, channels: ChannelCount, start: usize) -> Option<Self> {
        let next_output = ratio.outputs_before(start)?;
        let (source_frame, phase) = ratio.source_of(next_output)?;
        Some(Self {
            ratio,
            kernels: ratio.kernels(),
            history: History::new(channels, start),
            next_output,
            source_frame,
            phase,
            ended: false,
        })
    }

    fn can_emit(&self) -> bool {
        if self.ended {
            self.ratio.outputs_before(self.history.end()).is_none_or(|outputs| self.next_output < outputs)
        } else {
            self.source_frame + HALF_TAPS < self.history.end()
        }
    }

    fn emit(&self, frame: &mut [f32]) {
        let kernel = &self.kernels[self.phase];
        for (channel, output) in frame.iter_mut().enumerate() {
            *output = kernel
                .iter()
                .enumerate()
                .map(|(tap, weight)| {
                    let source = (self.source_frame + tap).checked_sub(HALF_TAPS - 1);
                    weight * source.map_or(0.0, |source| self.history.sample(source, channel))
                })
                .sum();
        }
    }

    fn advance(&mut self) {
        let advanced = self.phase + self.ratio.step;
        self.source_frame += advanced / self.ratio.phases;
        self.phase = advanced % self.ratio.phases;
        self.next_output += 1;
    }
}

impl Stage for Resampler {
    fn channels(&self) -> usize {
        self.history.channels()
    }

    fn push(&mut self, samples: &[f32]) {
        self.history.discard_before(self.source_frame.saturating_sub(HALF_TAPS - 1));
        self.history.append(samples);
    }

    fn end(&mut self) {
        self.ended = true;
    }

    fn pull(&mut self, output: &mut [f32]) -> usize {
        let mut frames = 0;
        for frame in output.chunks_exact_mut(self.channels()) {
            if !self.can_emit() {
                break;
            }
            self.emit(frame);
            self.advance();
            frames += 1;
        }
        frames
    }
}

fn kernel(fraction: f32, cutoff: f32) -> Kernel {
    let mut taps = [0.0; 2 * HALF_TAPS];
    for (tap, offset) in taps.iter_mut().zip(TAP_OFFSETS) {
        let distance = f32::from(offset) - fraction;
        let scaled = 2.0 * cutoff * PI * distance;
        let sinc = if scaled.abs() < f32::EPSILON { 1.0 } else { scaled.sin() / scaled };
        let phase = PI * distance / HALF_TAPS_WIDTH;
        let window = BLACKMAN_A0 + BLACKMAN_A1 * phase.cos() + BLACKMAN_A2 * (2.0 * phase).cos();
        *tap = 2.0 * cutoff * sinc * window;
    }
    let sum: f32 = taps.iter().sum();
    taps.map(|tap| tap / sum)
}

const fn greatest_common_divisor(first: u32, second: u32) -> u32 {
    let (mut a, mut b) = (first, second);
    while b != 0 {
        (a, b) = (b, a % b);
    }
    a
}

#[cfg(test)]
mod tests {
    use super::{Ratio, converter};
    use crate::golden::{self, resampler as expected};

    fn converted(ratio: Ratio, channels: u16, start: usize, input: &[f32], chunk: usize) -> Vec<f32> {
        golden::run(converter(ratio, golden::channels(channels), start).unwrap().as_mut(), input, chunk)
    }

    #[test]
    fn rate_conversion_matches_the_prototype_and_ignores_chunking() {
        let input = golden::noise(1, 257);
        let ratio = Ratio::new(48_000, 32_000).unwrap();
        let whole = converted(ratio, 1, 0, &input, 257);
        golden::assert_close(&whole, &golden::floats(&expected::RATE_48000_TO_32000), 2e-6);
        assert_eq!(whole, converted(ratio, 1, 0, &input, 7));
        assert_eq!(whole.len(), 172);
    }

    #[test]
    fn stereo_upsampling_matches_the_prototype() {
        let input = golden::interleave(&[golden::tone(golden::TONE_997_44K, 0.5, 400), golden::noise(2, 400)]);
        let output = converted(Ratio::new(44_100, 48_000).unwrap(), 2, 0, &input, 333);
        golden::assert_close(&output, &golden::floats(&expected::RATE_44100_TO_48000_STEREO), 2e-6);
    }

    #[test]
    fn a_later_start_keeps_the_output_grid_of_frame_zero() {
        let output = converted(Ratio::new(48_000, 44_100).unwrap(), 1, 19, &golden::noise(3, 700), 64);
        golden::assert_close(&output, &golden::floats(&expected::RATE_48000_TO_44100_FROM_19), 2e-6);
    }

    #[test]
    fn speed_changes_match_the_prototype() {
        let slow = converted(Ratio::new(50, 100).unwrap(), 1, 0, &golden::tone(golden::TONE_440_48K, 0.8, 300), 41);
        golden::assert_close(&slow, &golden::floats(&expected::SPEED_50), 2e-6);
        let input = golden::interleave(&[golden::noise(4, 1_000), golden::noise(5, 1_000)]);
        let fast = converted(Ratio::new(250, 100).unwrap(), 2, 0, &input, 1_000);
        golden::assert_close(&fast, &golden::floats(&expected::SPEED_250_STEREO), 2e-6);
    }

    #[test]
    fn an_identity_ratio_passes_samples_through() {
        let input = golden::noise(9, 50);
        assert_eq!(converted(Ratio::new(48_000, 48_000).unwrap(), 2, 0, &input, 6), input);
    }

    #[test]
    fn a_zero_rate_is_no_ratio() {
        assert_eq!(Ratio::new(0, 48_000), None);
        assert_eq!(Ratio::new(48_000, 0), None);
    }
}
