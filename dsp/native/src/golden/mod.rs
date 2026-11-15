// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

pub mod channel_map;
pub mod detail;
pub mod loudness;
pub mod mixer;
pub mod oklab;
pub mod projective;
pub mod resampler;
pub mod source_analysis;
pub mod time_stretch_mixed;
pub mod time_stretch_tone;
pub mod tone;

use crate::audio::Stage;
use crate::audio::format::{ChannelCount, SampleRate};
use crate::audio::speaker::{ChannelLayout, Speaker};
use crate::image::argb::Argb;

#[derive(Clone, Copy)]
pub struct Tone {
    cosine: u32,
    sine: u32,
}

pub const TONE_440_48K: Tone = Tone { cosine: 0x3f7f_9354, sine: 0x3d6b_c842 };
pub const TONE_1K_48K: Tone = Tone { cosine: 0x3f7d_cf55, sine: 0x3e05_a8a8 };
pub const TONE_997_44K: Tone = Tone { cosine: 0x3f7d_6bed, sine: 0x3e10_f80b };
pub const TONE_110_2K: Tone = Tone { cosine: 0x3f70_dd90, sine: 0x3ead_6f0f };
pub const TONE_60_1K: Tone = Tone { cosine: 0x3f6e_05d5, sine: 0x3ebc_7ad2 };
pub const TONE_45_1K: Tone = Tone { cosine: 0x3f75_d5cf, sine: 0x3e8e_d7ec };

const MULTIPLIER: u64 = 6_364_136_223_846_793_005;
const INCREMENT: u64 = 1_442_695_040_888_963_407;

fn generator(seed: u64) -> impl Iterator<Item = u64> {
    std::iter::successors(Some(seed), |state| Some(state.wrapping_mul(MULTIPLIER).wrapping_add(INCREMENT))).skip(1)
}

pub fn channels(count: u16) -> ChannelCount {
    ChannelCount::of(count).unwrap()
}

pub fn rate(hertz: u32) -> SampleRate {
    SampleRate::of(hertz).unwrap()
}

pub fn layout(speakers: &[Speaker]) -> ChannelLayout {
    ChannelLayout::new(speakers.into()).unwrap()
}

pub fn noise_pixels(seed: u64, count: usize) -> Vec<Argb> {
    generator(seed).take(count).map(|state| Argb::from_bits(u32::try_from(state >> 32).unwrap())).collect()
}

pub fn noise(seed: u64, count: usize) -> Vec<f32> {
    generator(seed)
        .take(count)
        .map(|state| f32::from(u16::try_from(state >> 48).unwrap().cast_signed()) / 32_768.0)
        .collect()
}

pub fn tone(tone: Tone, amplitude: f32, count: usize) -> Vec<f32> {
    let (cosine, sine) = (f32::from_bits(tone.cosine), f32::from_bits(tone.sine));
    std::iter::successors(Some((1.0_f32, 0.0_f32)), |(re, im)| Some((re * cosine - im * sine, re * sine + im * cosine)))
        .take(count)
        .map(|(_, im)| amplitude * im)
        .collect()
}

pub fn scaled(samples: &[f32], gain: f32) -> Vec<f32> {
    samples.iter().map(|sample| sample * gain).collect()
}

pub fn interleave(channels: &[Vec<f32>]) -> Vec<f32> {
    (0..channels[0].len()).flat_map(|frame| channels.iter().map(move |channel| channel[frame])).collect()
}

pub fn floats(bits: &[u32]) -> Vec<f32> {
    bits.iter().copied().map(f32::from_bits).collect()
}

pub fn doubles(bits: &[u64]) -> Vec<f64> {
    bits.iter().copied().map(f64::from_bits).collect()
}

pub fn run(stage: &mut dyn Stage, input: &[f32], chunk_frames: usize) -> Vec<f32> {
    let channels = stage.channels();
    let mut output = Vec::new();
    let mut block = vec![0.0; 97 * channels];
    let mut drain = |stage: &mut dyn Stage, output: &mut Vec<f32>| {
        loop {
            let frames = stage.pull(&mut block);
            output.extend_from_slice(&block[..frames * channels]);
            if frames == 0 {
                break;
            }
        }
    };
    for chunk in input.chunks(chunk_frames * channels) {
        stage.push(chunk);
        drain(stage, &mut output);
    }
    stage.end();
    drain(stage, &mut output);
    output
}

pub fn assert_close(actual: &[f32], expected: &[f32], tolerance: f32) {
    assert_eq!(actual.len(), expected.len(), "the output length differs");
    let worst = actual.iter().zip(expected).map(|(a, e)| (a - e).abs()).fold(0.0, f32::max);
    assert!(worst <= tolerance, "the largest difference is {worst}, more than {tolerance}");
}

pub fn assert_close_f64(actual: &[f64], expected: &[f64], tolerance: f64) {
    assert_eq!(actual.len(), expected.len(), "the output length differs");
    let worst = actual.iter().zip(expected).map(|(a, e)| (a - e).abs()).fold(0.0, f64::max);
    assert!(worst <= tolerance, "the largest difference is {worst}, more than {tolerance}");
}

pub fn assert_pixels_close(actual: &[Argb], expected: &[u32]) {
    assert_eq!(actual.len(), expected.len(), "the pixel count differs");
    let channels = |pixel: u32| pixel.to_be_bytes().map(i16::from);
    for (index, (actual, expected)) in actual.iter().map(|pixel| pixel.bits()).zip(expected).enumerate() {
        let off_by_more = channels(actual).iter().zip(channels(*expected)).any(|(a, e)| (a - e).abs() > 1);
        assert!(!off_by_more, "pixel {index} is {actual:08x}, the prototype {expected:08x}");
    }
}
