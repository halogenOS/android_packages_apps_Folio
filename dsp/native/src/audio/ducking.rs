// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

use super::format::{ChannelCount, SampleRate};
use crate::numeric::f32_from;

const WINDOWS_PER_SECOND: u32 = 20;
const ATTACK_SECONDS: f32 = 0.01;
const RELEASE_SECONDS: f32 = 0.3;
const PER_MILLE: u16 = 1_000;

#[derive(Clone, Copy, Debug, PartialEq)]
pub struct Strength(f32);

impl Strength {
    pub fn per_mille(value: u16) -> Option<Self> {
        (1..=PER_MILLE).contains(&value).then(|| Self(f32::from(value) / f32::from(PER_MILLE)))
    }
}

#[derive(Clone, Copy)]
pub struct Timing {
    window: usize,
    window_length: f32,
    attack: f32,
    release: f32,
}

impl Timing {
    pub fn new(sample_rate: SampleRate) -> Option<Self> {
        let window = (sample_rate.hertz() / WINDOWS_PER_SECOND).max(1);
        let rate = f32_from(sample_rate.hertz())?;
        Some(Self {
            window: usize::try_from(window).ok()?,
            window_length: f32_from(window)?,
            attack: 1.0 - (-1.0 / (rate * ATTACK_SECONDS)).exp(),
            release: 1.0 - (-1.0 / (rate * RELEASE_SECONDS)).exp(),
        })
    }
}

pub struct Envelope {
    timing: Timing,
    squares: Vec<f32>,
    position: usize,
    square_sum: f32,
    channel_count: f32,
    strength: Strength,
    gain: f32,
}

impl Envelope {
    pub fn new(timing: Timing, channels: ChannelCount, strength: Strength) -> Self {
        Self {
            timing,
            squares: vec![0.0; timing.window],
            position: 0,
            square_sum: 0.0,
            channel_count: channels.to_f32(),
            strength,
            gain: 1.0,
        }
    }

    pub const fn set_strength(&mut self, strength: Strength) {
        self.strength = strength;
    }

    pub fn follow(&mut self, frame: &[f32]) -> f32 {
        let square = frame.iter().map(|sample| sample * sample).sum::<f32>() / self.channel_count;
        self.square_sum += square - self.squares[self.position];
        self.squares[self.position] = square;
        self.position = (self.position + 1) % self.squares.len();
        if self.position == 0 {
            self.square_sum = self.squares.iter().sum();
        }
        let rms = (self.square_sum / self.timing.window_length).max(0.0).sqrt().min(1.0);
        let target = 1.0 - self.strength.0 * rms;
        let coefficient = if target < self.gain { self.timing.attack } else { self.timing.release };
        self.gain += (target - self.gain) * coefficient;
        self.gain
    }
}

#[cfg(test)]
mod tests {
    use super::{Envelope, Strength, Timing};
    use crate::golden;

    #[test]
    fn strength_lies_above_zero_up_to_one_thousand_per_mille() {
        assert_eq!(Strength::per_mille(0), None);
        assert_eq!(Strength::per_mille(1_001), None);
        assert_eq!(Strength::per_mille(500), Some(Strength(0.5)));
    }

    #[test]
    fn loud_input_lowers_the_gain_and_silence_releases_it() {
        let timing = Timing::new(golden::rate(1_000)).unwrap();
        let mut envelope = Envelope::new(timing, golden::channels(1), Strength::per_mille(1_000).unwrap());
        let ducked = (0..200).map(|_| envelope.follow(&[1.0])).last().unwrap();
        let released = (0..2_000).map(|_| envelope.follow(&[0.0])).last().unwrap();
        assert!(ducked < 0.05, "the gain stayed at {ducked}");
        assert!(released > 0.99, "the gain returned only to {released}");
    }
}
