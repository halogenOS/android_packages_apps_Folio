// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

use super::Stage;
use super::format::{ChannelCount, SampleRate};
use super::history::History;
use super::resampler::{Ratio, converter};
use crate::numeric::f32_from;
use std::f32::consts::PI;
use std::num::NonZeroUsize;

const ANCHOR_SECONDS: usize = 2;
const WINDOWS_PER_SECOND: u32 = 50;
const SHORTEST_WINDOW: u32 = 16;
const LONGEST_WINDOW: u32 = 2_048;
const SEARCH_RANGES_PER_SECOND: u32 = 100;
const SILENCE_ENERGY: f64 = 1e-6;
const TRANSIENT_ENERGY_RATIO: f64 = 4.0;

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum StretchError {
    SampleRateOutOfRange,
    StartOutOfRange,
    OutputTooLong,
}

#[derive(Clone, Copy)]
pub struct Speed {
    played: NonZeroUsize,
    normal: NonZeroUsize,
    ratio: Ratio,
}

impl Speed {
    pub fn of(played: u32, normal: u32) -> Option<Self> {
        Some(Self {
            played: NonZeroUsize::new(usize::try_from(played).ok()?)?,
            normal: NonZeroUsize::new(usize::try_from(normal).ok()?)?,
            ratio: Ratio::new(played, normal)?,
        })
    }

    const fn result_frames(self, source_frames: usize) -> usize {
        (source_frames * self.normal.get()).div_ceil(self.played.get())
    }

    const fn source_frames(self, result_frames: usize) -> usize {
        result_frames * self.played.get() / self.normal.get()
    }
}

pub fn speed_change(
    speed: Speed,
    channels: ChannelCount,
    start: usize,
    output_frames: usize,
) -> Result<Box<dyn Stage>, StretchError> {
    let converter = converter(speed.ratio, channels, start).ok_or(StretchError::StartOutOfRange)?;
    limited(converter, channels, output_frames)
}

pub fn pitch_keeping_stretch(
    sample_rate: SampleRate,
    speed: Speed,
    channels: ChannelCount,
    output_frames: usize,
) -> Result<Box<dyn Stage>, StretchError> {
    let wsola = Wsola::new(sample_rate, speed, channels, output_frames).ok_or(StretchError::SampleRateOutOfRange)?;
    limited(Box::new(wsola), channels, output_frames)
}

fn limited(
    inner: Box<dyn Stage>,
    channels: ChannelCount,
    output_frames: usize,
) -> Result<Box<dyn Stage>, StretchError> {
    let remaining_samples = output_frames.checked_mul(channels.get()).ok_or(StretchError::OutputTooLong)?;
    Ok(Box::new(Limited { inner, remaining_samples }))
}

struct Limited {
    inner: Box<dyn Stage>,
    remaining_samples: usize,
}

impl Stage for Limited {
    fn channels(&self) -> usize {
        self.inner.channels()
    }

    fn push(&mut self, samples: &[f32]) {
        if self.remaining_samples > 0 {
            self.inner.push(samples);
        }
    }

    fn end(&mut self) {
        self.inner.end();
    }

    fn pull(&mut self, output: &mut [f32]) -> usize {
        let capacity = output.len().min(self.remaining_samples);
        let frames = self.inner.pull(&mut output[..capacity]);
        self.remaining_samples -= frames * self.channels();
        frames
    }
}

struct Wsola {
    speed: Speed,
    anchor_frames: usize,
    output_frames: usize,
    window: usize,
    hop: usize,
    search: usize,
    hop_samples: f64,
    fade_in: Vec<f32>,
    history: History,
    next_output: usize,
    segment_input_anchor: usize,
    segment_output_anchor: usize,
    next_input_anchor: usize,
    candidate: Vec<f32>,
    previous_tail: Option<Vec<f32>>,
    pending: Vec<f32>,
    pending_start: usize,
    ended: bool,
}

impl Wsola {
    fn new(sample_rate: SampleRate, speed: Speed, channels: ChannelCount, output_frames: usize) -> Option<Self> {
        let hertz = sample_rate.hertz();
        let window = (hertz / WINDOWS_PER_SECOND).clamp(SHORTEST_WINDOW, LONGEST_WINDOW);
        let hop = window / 2;
        let hop_width = f32_from(hop + 1)?;
        let hop_frames = usize::try_from(hop).ok()?;
        let fade_in = std::iter::successors(Some(1.0_f32), |index| Some(index + 1.0))
            .take(hop_frames)
            .map(|index| 0.5 - 0.5 * (PI * index / hop_width).cos())
            .collect();
        let anchor_frames = ANCHOR_SECONDS * usize::try_from(hertz).ok()?;
        Some(Self {
            speed,
            anchor_frames,
            output_frames,
            window: usize::try_from(window).ok()?,
            hop: hop_frames,
            search: usize::try_from((hertz / SEARCH_RANGES_PER_SECOND).max(1)).ok()?,
            hop_samples: f64::from(hop) * f64::from(channels.to_f32()),
            fade_in,
            history: History::new(channels, 0),
            next_output: 0,
            segment_input_anchor: 0,
            segment_output_anchor: 0,
            next_input_anchor: anchor_frames,
            candidate: Vec::new(),
            previous_tail: None,
            pending: Vec::new(),
            pending_start: 0,
            ended: false,
        })
    }

    fn expected_output(&self) -> usize {
        self.speed.result_frames(self.history.end()).min(self.output_frames)
    }

    fn desired_input_start(&self) -> usize {
        self.segment_input_anchor + self.speed.source_frames(self.next_output - self.segment_output_anchor)
    }

    fn restart_at_anchor(&mut self) {
        let anchor_output = self.speed.result_frames(self.next_input_anchor);
        if self.next_output >= anchor_output {
            self.segment_input_anchor = self.next_input_anchor;
            self.segment_output_anchor = self.next_output;
            self.next_input_anchor += self.anchor_frames;
            self.previous_tail = None;
        }
    }

    fn produce_hop(&mut self) -> bool {
        let expected = self.expected_output();
        let target = if self.ended { expected } else { expected - expected % self.hop };
        if self.next_output >= target {
            return false;
        }
        self.restart_at_anchor();
        let desired = self.desired_input_start();
        if !self.ended && desired + self.search + self.window > self.history.end() {
            return false;
        }
        self.emit_hop(desired, expected);
        self.next_output += self.hop;
        true
    }

    fn emit_hop(&mut self, desired: usize, expected: usize) {
        let channels = self.history.channels();
        let start = self.best_input_start(desired);
        let history = &self.history;
        self.candidate.clear();
        self.candidate.extend(
            (start..start + self.window)
                .flat_map(|frame| (0..channels).map(move |channel| history.sample(frame, channel))),
        );
        let (head, tail) = self.candidate.split_at(self.hop * channels);
        self.pending.clear();
        self.pending.extend_from_slice(head);
        self.pending_start = 0;
        if let Some(previous) = &self.previous_tail {
            let correlation = correlation(channels, previous, head);
            for (frame, (mixed, earlier)) in
                self.pending.chunks_exact_mut(channels).zip(previous.chunks_exact(channels)).enumerate()
            {
                let linear_in = self.fade_in[frame];
                let linear_out = 1.0 - linear_in;
                let earlier_gain = correlation * linear_out + (1.0 - correlation) * linear_out.sqrt();
                let candidate_gain = correlation * linear_in + (1.0 - correlation) * linear_in.sqrt();
                for (sample, earlier) in mixed.iter_mut().zip(earlier) {
                    *sample = earlier * earlier_gain + *sample * candidate_gain;
                }
            }
        }
        let previous_tail = self.previous_tail.get_or_insert_with(Vec::new);
        previous_tail.clear();
        previous_tail.extend_from_slice(tail);
        self.pending.truncate(self.hop.min(expected - self.next_output) * channels);
    }

    fn energy_at(&self, start: usize) -> f64 {
        (start..start + self.hop)
            .flat_map(|frame| (0..self.history.channels()).map(move |channel| self.history.sample(frame, channel)))
            .map(|sample| f64::from(sample) * f64::from(sample))
            .sum()
    }

    fn best_input_start(&self, desired: usize) -> usize {
        let Some(previous) = &self.previous_tail else {
            return desired;
        };
        let earlier_energy: f64 = previous.iter().map(|sample| f64::from(*sample) * f64::from(*sample)).sum();
        if earlier_energy < SILENCE_ENERGY * self.hop_samples
            || self.energy_at(desired) > earlier_energy * TRANSIENT_ENERGY_RATIO
        {
            return desired.max(self.segment_input_anchor);
        }
        let channels = self.history.channels();
        let mut best = (desired.saturating_sub(self.search).max(self.segment_input_anchor), f64::INFINITY);
        for candidate in best.0..=desired + self.search {
            let difference: f64 = (0..self.hop)
                .map(|frame| self.history.sample(candidate + frame, 0) - previous[frame * channels])
                .map(|delta| f64::from(delta * delta))
                .sum();
            if difference < best.1 {
                best = (candidate, difference);
            }
            if best.1 <= 0.0 {
                break;
            }
        }
        best.0
    }
}

fn correlation(channels: usize, previous: &[f32], candidate: &[f32]) -> f32 {
    let firsts = previous.iter().step_by(channels).zip(candidate.iter().step_by(channels));
    let (product, earlier_energy, candidate_energy) = firsts.fold((0.0, 0.0, 0.0), |(p, e, c), (earlier, current)| {
        (p + earlier * current, e + earlier * earlier, c + current * current)
    });
    if earlier_energy > 0.0 && candidate_energy > 0.0 {
        (product / (earlier_energy * candidate_energy).sqrt()).clamp(0.0, 1.0)
    } else {
        0.0
    }
}

impl Stage for Wsola {
    fn channels(&self) -> usize {
        self.history.channels()
    }

    fn push(&mut self, samples: &[f32]) {
        let first_needed = self.desired_input_start().saturating_sub(self.search).max(self.segment_input_anchor);
        self.history.discard_before(first_needed);
        self.history.append(samples);
    }

    fn end(&mut self) {
        self.ended = true;
    }

    fn pull(&mut self, output: &mut [f32]) -> usize {
        let mut written = 0;
        while written < output.len() && (self.pending_start < self.pending.len() || self.produce_hop()) {
            let count = (output.len() - written).min(self.pending.len() - self.pending_start);
            output[written..written + count].copy_from_slice(&self.pending[self.pending_start..][..count]);
            written += count;
            self.pending_start += count;
        }
        written / self.channels()
    }
}

#[cfg(test)]
mod tests {
    use super::{Speed, StretchError, pitch_keeping_stretch, speed_change};
    use crate::golden::{self, time_stretch_mixed, time_stretch_tone};

    const NORMAL_PERCENT: u32 = 100;

    fn speed(percent: u32) -> Speed {
        Speed::of(percent, NORMAL_PERCENT).unwrap()
    }

    fn stretched(rate: u32, percent: u32, channels: u16, input: &[f32], chunk: usize) -> Vec<f32> {
        let output_frames = speed(percent).result_frames(input.len() / usize::from(channels));
        let mut stage =
            pitch_keeping_stretch(golden::rate(rate), speed(percent), golden::channels(channels), output_frames)
                .unwrap();
        golden::run(stage.as_mut(), input, chunk)
    }

    #[test]
    fn double_speed_with_kept_pitch_matches_the_prototype_across_an_anchor() {
        let input = golden::tone(golden::TONE_110_2K, 0.7, 4_400);
        let output = stretched(2_000, 200, 1, &input, 1_000);
        golden::assert_close(&output, &golden::floats(&time_stretch_tone::KEEP_PITCH_200), 1e-5);
        assert_eq!(output, stretched(2_000, 200, 1, &input, 37));
    }

    #[test]
    fn double_speed_without_kept_pitch_resamples() {
        let input = golden::tone(golden::TONE_60_1K, 0.6, 1_000);
        let mut stage = speed_change(speed(200), golden::channels(1), 0, speed(200).result_frames(1_000)).unwrap();
        let output = golden::run(stage.as_mut(), &input, 1_000);
        golden::assert_close(&output, &golden::floats(&time_stretch_tone::PLAIN_200), 2e-6);
    }

    #[test]
    fn full_rate_stretch_matches_the_prototype() {
        let input = golden::tone(golden::TONE_440_48K, 0.75, 9_600);
        let output = stretched(48_000, 200, 1, &input, 1_000);
        let every_16th: Vec<f32> = output.iter().step_by(16).copied().collect();
        let expected = golden::floats(&time_stretch_tone::KEEP_PITCH_200_AT_48000_EVERY_16TH);
        golden::assert_close(&every_16th, &expected, 1e-5);
    }

    #[test]
    fn stereo_and_slow_stretches_match_the_prototype() {
        let input = golden::interleave(&[
            golden::tone(golden::TONE_60_1K, 0.5, 1_500),
            golden::scaled(&golden::noise(6, 1_500), 0.3),
        ]);
        let stereo = stretched(1_000, 150, 2, &input, 1_000);
        golden::assert_close(&stereo, &golden::floats(&time_stretch_mixed::KEEP_PITCH_150_STEREO), 1e-5);
        let slow = stretched(1_000, 75, 1, &golden::tone(golden::TONE_45_1K, 0.6, 900), 1_000);
        golden::assert_close(&slow, &golden::floats(&time_stretch_mixed::KEEP_PITCH_75), 1e-5);
    }

    #[test]
    fn the_output_stops_at_the_requested_length() {
        let input = golden::noise(11, 3_000);
        let mut stage = pitch_keeping_stretch(golden::rate(8_000), speed(150), golden::channels(1), 1_234).unwrap();
        assert_eq!(golden::run(stage.as_mut(), &input, 500).len(), 1_234);
    }

    #[test]
    fn an_output_longer_than_memory_can_count_is_refused() {
        let refused = speed_change(speed(150), golden::channels(2), 0, usize::MAX).err();
        assert_eq!(refused, Some(StretchError::OutputTooLong));
    }
}
