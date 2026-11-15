// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

use super::format::SampleRate;
use super::samples::{SampleError, finite};
use super::speaker::{ChannelLayout, Speaker};
use std::collections::BTreeMap;
use std::f64::consts::PI;

const LOUDNESS_OFFSET: f64 = -0.691;
const ABSOLUTE_GATE_LUFS: f64 = -70.0;
const RELATIVE_GATE_LU: f64 = 10.0;
const HOPS_PER_SECOND: u64 = 10;
const HOPS_PER_BLOCK: usize = 4;
const BIN_MANTISSA_SHIFT: u32 = 44;
const SHELF_FREQUENCY: f64 = 1_681.974_450_955_532;
const SHELF_GAIN_DB: f64 = 3.999_843_853_973_347;
const SHELF_Q: f64 = 0.707_175_236_955_419_3;
const SHELF_BAND_GAIN_EXPONENT: f64 = 0.499_666_774_154_541_6;
const PASS_FREQUENCY: f64 = 38.135_470_876_139_82;
const PASS_Q: f64 = 0.500_327_037_323_877_3;

#[derive(Clone, Copy, Debug, PartialEq)]
pub struct Coefficients {
    b0: f64,
    b1: f64,
    b2: f64,
    a1: f64,
    a2: f64,
}

#[derive(Clone, Copy)]
struct Biquad {
    coefficients: Coefficients,
    inputs: [f64; 2],
    outputs: [f64; 2],
}

impl Biquad {
    const fn new(coefficients: Coefficients) -> Self {
        Self { coefficients, inputs: [0.0; 2], outputs: [0.0; 2] }
    }

    fn filter(&mut self, sample: f64) -> f64 {
        let Coefficients { b0, b1, b2, a1, a2 } = self.coefficients;
        let output =
            b0 * sample + b1 * self.inputs[0] + b2 * self.inputs[1] - a1 * self.outputs[0] - a2 * self.outputs[1];
        self.inputs = [sample, self.inputs[0]];
        self.outputs = [output, self.outputs[0]];
        output
    }
}

pub fn k_weighting(sample_rate: SampleRate) -> [Coefficients; 2] {
    let rate = f64::from(sample_rate.hertz());
    let shelf_k = (PI * SHELF_FREQUENCY / rate).tan();
    let shelf_high_gain = 10.0_f64.powf(SHELF_GAIN_DB / 20.0);
    let shelf_band_gain = shelf_high_gain.powf(SHELF_BAND_GAIN_EXPONENT);
    let shelf_denominator = 1.0 + shelf_k / SHELF_Q + shelf_k * shelf_k;
    let pass_k = (PI * PASS_FREQUENCY / rate).tan();
    let pass_denominator = 1.0 + pass_k / PASS_Q + pass_k * pass_k;
    [
        Coefficients {
            b0: (shelf_high_gain + shelf_band_gain * shelf_k / SHELF_Q + shelf_k * shelf_k) / shelf_denominator,
            b1: 2.0 * (shelf_k * shelf_k - shelf_high_gain) / shelf_denominator,
            b2: (shelf_high_gain - shelf_band_gain * shelf_k / SHELF_Q + shelf_k * shelf_k) / shelf_denominator,
            a1: 2.0 * (shelf_k * shelf_k - 1.0) / shelf_denominator,
            a2: (1.0 - shelf_k / SHELF_Q + shelf_k * shelf_k) / shelf_denominator,
        },
        Coefficients {
            b0: 1.0,
            b1: -2.0,
            b2: 1.0,
            a1: 2.0 * (pass_k * pass_k - 1.0) / pass_denominator,
            a2: (1.0 - pass_k / PASS_Q + pass_k * pass_k) / pass_denominator,
        },
    ]
}

fn loudness(energy: f64) -> f64 {
    LOUDNESS_OFFSET + 10.0 * energy.log10()
}

#[derive(Clone, Copy, Default)]
struct Hop {
    energy: f64,
    frames: f64,
}

impl Hop {
    fn add(self, other: Self) -> Self {
        Self { energy: self.energy + other.energy, frames: self.frames + other.frames }
    }
}

#[derive(Clone, Copy, Default)]
struct Bin {
    energy: f64,
    blocks: f64,
}

impl Bin {
    fn mean(self) -> f64 {
        self.energy / self.blocks
    }

    fn add(self, other: Self) -> Self {
        Self { energy: self.energy + other.energy, blocks: self.blocks + other.blocks }
    }

    fn sum<'a>(bins: impl Iterator<Item = &'a Self>) -> Self {
        bins.fold(Self::default(), |sum, bin| sum.add(*bin))
    }
}

pub struct LoudnessMeter {
    sample_rate: u64,
    weights: Vec<f64>,
    filters: Vec<[Biquad; 2]>,
    frames: u64,
    hops: u64,
    current: Hop,
    recent: [Option<Hop>; HOPS_PER_BLOCK],
    gated_energy: f64,
    bins: BTreeMap<u64, Bin>,
    sample_peak: f32,
}

impl LoudnessMeter {
    pub fn new(sample_rate: SampleRate, layout: &ChannelLayout) -> Self {
        let filters = k_weighting(sample_rate).map(Biquad::new);
        Self {
            sample_rate: u64::from(sample_rate.hertz()),
            filters: vec![filters; layout.channels().get()],
            weights: layout.speakers().iter().copied().map(Speaker::loudness_weight).collect(),
            frames: 0,
            hops: 0,
            current: Hop::default(),
            recent: [None; HOPS_PER_BLOCK],
            gated_energy: 10.0_f64.powf((ABSOLUTE_GATE_LUFS - LOUDNESS_OFFSET) / 10.0),
            bins: BTreeMap::new(),
            sample_peak: 0.0,
        }
    }

    pub const fn channels(&self) -> usize {
        self.weights.len()
    }

    pub fn append(&mut self, samples: &[f32]) -> Result<(), SampleError> {
        for frame in finite(samples)?.chunks_exact(self.channels()) {
            let mut energy = 0.0;
            for ((sample, weight), [shelf, pass]) in frame.iter().zip(&self.weights).zip(&mut self.filters) {
                self.sample_peak = self.sample_peak.max(sample.abs());
                let weighted = pass.filter(shelf.filter(f64::from(*sample)));
                energy += weight * weighted * weighted;
            }
            self.current = self.current.add(Hop { energy, frames: 1.0 });
            self.frames += 1;
            if self.frames == (self.hops + 1) * self.sample_rate / HOPS_PER_SECOND {
                self.close_hop();
            }
        }
        Ok(())
    }

    fn close_hop(&mut self) {
        self.recent.rotate_left(1);
        self.recent[HOPS_PER_BLOCK - 1] = Some(std::mem::take(&mut self.current));
        self.hops += 1;
        if let Some(block) = self.recent.iter().try_fold(Hop::default(), |sum, hop| hop.map(|hop| sum.add(hop))) {
            let energy = block.energy / block.frames;
            if energy >= self.gated_energy {
                let bin = self.bins.entry(energy.to_bits() >> BIN_MANTISSA_SHIFT).or_default();
                *bin = bin.add(Bin { energy, blocks: 1.0 });
            }
        }
    }

    pub fn integrated_lufs(&self) -> Option<f64> {
        let absolute = Bin::sum(self.bins.values());
        (absolute.blocks > 0.0).then(|| {
            let gate = loudness(absolute.mean()) - RELATIVE_GATE_LU;
            loudness(Bin::sum(self.bins.values().filter(|bin| loudness(bin.mean()) >= gate)).mean())
        })
    }

    pub const fn sample_peak(&self) -> f32 {
        self.sample_peak
    }
}

#[cfg(test)]
mod tests {
    use super::{LoudnessMeter, k_weighting};
    use crate::audio::samples::SampleError;
    use crate::audio::speaker::Speaker::{self, BackLeft, BackRight, FrontCenter, FrontLeft, FrontRight, LowFrequency};
    use crate::golden::{self, loudness as expected};

    const MONO: &[Speaker] = &[FrontLeft];
    const STEREO: &[Speaker] = &[FrontLeft, FrontRight];

    fn measured(sample_rate: u32, speakers: &[Speaker], samples: &[f32]) -> (Option<f64>, f64) {
        let mut meter = LoudnessMeter::new(golden::rate(sample_rate), &golden::layout(speakers));
        for block in samples.chunks(1_013 * speakers.len()) {
            meter.append(block).unwrap();
        }
        (meter.integrated_lufs(), f64::from(meter.sample_peak()))
    }

    fn assert_measured(actual: (Option<f64>, f64), expected: &[u64; 2], tolerance: f64) {
        let expected = (f64::from_bits(expected[0]), f64::from_bits(expected[1]));
        let matches = actual.0.is_some_and(|lufs| (lufs - expected.0).abs() <= tolerance);
        assert!(matches, "measured {:?} LUFS, the prototype {}", actual.0, expected.0);
        assert!(actual.1.total_cmp(&expected.1).is_eq(), "peak {} against {}", actual.1, expected.1);
    }

    fn tone(amplitude: f32, frames: usize) -> Vec<f32> {
        golden::tone(golden::TONE_1K_48K, amplitude, frames)
    }

    #[test]
    fn coefficients_at_48000_hz_are_the_published_ones() {
        let published = [
            [
                1.535_124_859_586_97, -2.691_696_189_406_38, 1.198_392_810_852_85, -1.690_659_293_182_41,
                0.732_480_774_215_85,
            ],
            [1.0, -2.0, 1.0, -1.990_047_454_833_98, 0.990_072_250_366_21],
        ];
        for (filter, expected) in k_weighting(golden::rate(48_000)).iter().zip(published) {
            let actual = [filter.b0, filter.b1, filter.b2, filter.a1, filter.a2];
            golden::assert_close_f64(&actual, &expected, 1e-12);
        }
    }

    #[test]
    fn measurements_match_the_prototype() {
        assert_measured(measured(48_000, MONO, &tone(0.1, 144_000)), &expected::CALIBRATION_TONE, 1e-9);
        let stereo = golden::interleave(&[tone(0.5, 96_000), golden::scaled(&golden::noise(8, 96_000), 0.1)]);
        assert_measured(measured(48_000, STEREO, &stereo), &expected::STEREO, 1e-9);
        let gated = [tone(0.5, 96_000), tone(0.005, 96_000)].concat();
        assert_measured(measured(48_000, MONO, &gated), &expected::RELATIVE_GATE, 1e-9);
        let gains = [0.2, 0.2, 0.1, 0.5, 0.15, 0.15];
        let surround: Vec<Vec<f32>> =
            (9..).zip(gains).map(|(seed, gain)| golden::scaled(&golden::noise(seed, 48_000), gain)).collect();
        let speakers = [FrontLeft, FrontRight, FrontCenter, LowFrequency, BackLeft, BackRight];
        assert_measured(measured(48_000, &speakers, &golden::interleave(&surround)), &expected::SURROUND_51, 1e-9);
        let unknown = golden::interleave(&[
            golden::scaled(&golden::noise(15, 66_150), 0.25),
            golden::scaled(&golden::noise(16, 66_150), 0.05),
        ]);
        assert_measured(measured(44_100, STEREO, &unknown), &expected::UNKNOWN_LAYOUT_44100, 1e-9);
    }

    #[test]
    fn hops_at_a_rate_not_divisible_by_ten_follow_the_100_ms_grid() {
        let samples = golden::scaled(&golden::noise(17, 22_050), 0.3);
        assert_measured(measured(11_025, MONO, &samples), &expected::RATE_11025, 0.02);
    }

    #[test]
    fn ten_minutes_of_steady_tone_keep_the_bins_of_the_first_minute() {
        let mut meter = LoudnessMeter::new(golden::rate(8_000), &golden::layout(MONO));
        let second = golden::tone(golden::TONE_440_48K, 0.5, 8_000);
        let append_seconds = |meter: &mut LoudnessMeter, count: usize| {
            (0..count).for_each(|_| meter.append(&second).unwrap());
        };
        append_seconds(&mut meter, 60);
        let first_minute = meter.bins.len();
        append_seconds(&mut meter, 540);
        assert_eq!(meter.bins.len(), first_minute);
        assert!(meter.integrated_lufs().is_some());
    }

    #[test]
    fn silence_has_no_integrated_loudness() {
        assert_eq!(measured(48_000, MONO, &[0.0; 1_024]), (None, 0.0));
    }

    #[test]
    fn a_non_finite_sample_is_refused_before_any_frame_is_counted() {
        let mut meter = LoudnessMeter::new(golden::rate(48_000), &golden::layout(MONO));
        assert_eq!(meter.append(&[0.5, f32::NAN]), Err(SampleError::NonFinite));
        assert_eq!(meter.frames, 0);
    }
}
