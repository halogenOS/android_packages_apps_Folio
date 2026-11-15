// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

use super::speaker::{ChannelLayout, Side, Speaker};
use std::f32::consts::FRAC_1_SQRT_2;

enum Rule {
    Copy,
    Spread { centre: bool },
    Mix { gain: f32 },
    Fold,
    Match,
}

const fn unit(condition: bool) -> f32 {
    if condition { 1.0 } else { 0.0 }
}

impl Rule {
    fn between(inputs: &ChannelLayout, outputs: &ChannelLayout) -> Self {
        match (inputs.speakers().len(), outputs.speakers().len()) {
            (1, 1) => Self::Copy,
            (1, _) => Self::Spread { centre: outputs.speakers().contains(&Speaker::FrontCenter) },
            (_, 1) => {
                let heard = inputs.speakers().iter().map(|speaker| unit(speaker.side() != Side::LowFrequency));
                Self::Mix { gain: 1.0 / heard.sum::<f32>().sqrt() }
            }
            (_, 2) => Self::Fold,
            _ => Self::Match,
        }
    }

    fn gain(&self, input: Speaker, output: Speaker) -> f32 {
        match *self {
            Self::Copy => 1.0,
            Self::Spread { centre: true } => unit(output == Speaker::FrontCenter),
            Self::Spread { centre: false } => {
                FRAC_1_SQRT_2 * unit(matches!(output, Speaker::FrontLeft | Speaker::FrontRight))
            }
            Self::Mix { gain } => {
                if input.side() == Side::LowFrequency {
                    0.0
                } else {
                    gain
                }
            }
            Self::Fold => fold(input, output),
            Self::Match => unit(input == output),
        }
    }
}

fn fold(input: Speaker, output: Speaker) -> f32 {
    match (input.side(), output.side()) {
        _ if input == output => 1.0,
        (Side::Centre, Side::Left | Side::Right) | (Side::Left, Side::Left) | (Side::Right, Side::Right) => {
            FRAC_1_SQRT_2
        }
        _ => 0.0,
    }
}

pub struct ChannelMap {
    inputs: usize,
    outputs: usize,
    matrix: Vec<f32>,
}

impl ChannelMap {
    pub fn new(inputs: &ChannelLayout, outputs: &ChannelLayout) -> Self {
        let rule = &Rule::between(inputs, outputs);
        let matrix = outputs
            .speakers()
            .iter()
            .flat_map(|&output| inputs.speakers().iter().map(move |&input| rule.gain(input, output)))
            .collect();
        Self { inputs: inputs.channels().get(), outputs: outputs.channels().get(), matrix }
    }

    pub const fn inputs(&self) -> usize {
        self.inputs
    }

    pub const fn outputs(&self) -> usize {
        self.outputs
    }

    pub fn apply(&self, input: &[f32], output: &mut [f32]) {
        for (source, target) in input.chunks_exact(self.inputs).zip(output.chunks_exact_mut(self.outputs)) {
            for (sample, gains) in target.iter_mut().zip(self.matrix.chunks_exact(self.inputs)) {
                *sample = source.iter().zip(gains).map(|(value, gain)| value * gain).sum();
            }
        }
    }
}

#[cfg(test)]
mod tests {
    use super::ChannelMap;
    use crate::audio::speaker::Speaker::{
        self, BackCenter, BackLeft, BackRight, FrontCenter, FrontLeft, FrontRight, LowFrequency, SideLeft, SideRight,
    };
    use crate::golden::{self, channel_map as expected};

    const MONO: &[Speaker] = &[FrontLeft];
    const STEREO: &[Speaker] = &[FrontLeft, FrontRight];
    const THREE_FRONT: &[Speaker] = &[FrontLeft, FrontRight, FrontCenter];
    const QUAD: &[Speaker] = &[FrontLeft, FrontRight, BackLeft, BackRight];
    const PENTA: &[Speaker] = &[FrontLeft, FrontRight, FrontCenter, BackLeft, BackRight];
    const SURROUND_51: &[Speaker] = &[FrontLeft, FrontRight, FrontCenter, LowFrequency, BackLeft, BackRight];
    const SURROUND_71: &[Speaker] =
        &[FrontLeft, FrontRight, FrontCenter, LowFrequency, BackLeft, BackRight, SideLeft, SideRight];

    fn map(inputs: &[Speaker], outputs: &[Speaker]) -> ChannelMap {
        ChannelMap::new(&golden::layout(inputs), &golden::layout(outputs))
    }

    fn mapped(inputs: &[Speaker], outputs: &[Speaker], seed: u64) -> Vec<f32> {
        let input = golden::noise(seed, 23 * inputs.len());
        let mut output = vec![0.0; 23 * outputs.len()];
        map(inputs, outputs).apply(&input, &mut output);
        output
    }

    fn single(inputs: &[Speaker], speaker: Speaker, outputs: &[Speaker]) -> Vec<f32> {
        let input: Vec<f32> = inputs.iter().map(|input| if *input == speaker { 1.0 } else { 0.0 }).collect();
        let mut output = vec![f32::NAN; outputs.len()];
        map(inputs, outputs).apply(&input, &mut output);
        output
    }

    #[test]
    fn layout_pairs_without_surround_mix_ups_match_the_prototype() {
        let cases: [(&[Speaker], &[Speaker], &[u32]); 7] = [
            (MONO, STEREO, &expected::FROM_1_TO_2),
            (STEREO, MONO, &expected::FROM_2_TO_1),
            (SURROUND_51, STEREO, &expected::FROM_6_TO_2),
            (MONO, SURROUND_51, &expected::FROM_1_TO_6),
            (THREE_FRONT, PENTA, &expected::FROM_3_TO_5),
            (STEREO, SURROUND_51, &expected::FROM_2_TO_6),
            (PENTA, THREE_FRONT, &expected::FROM_5_TO_3),
        ];
        for (seed, (inputs, outputs, expected)) in [30, 31, 32, 33, 35, 37, 38].into_iter().zip(cases) {
            golden::assert_close(&mapped(inputs, outputs, seed), &golden::floats(expected), 1e-6);
        }
    }

    #[test]
    fn each_speaker_folds_into_its_own_side_of_stereo() {
        let half = std::f32::consts::FRAC_1_SQRT_2;
        for (layout, speaker, folded) in [
            (QUAD, BackLeft, [half, 0.0]),
            (QUAD, BackRight, [0.0, half]),
            (SURROUND_71, LowFrequency, [0.0, 0.0]),
            (SURROUND_71, BackLeft, [half, 0.0]),
            (SURROUND_71, BackRight, [0.0, half]),
            (SURROUND_71, SideLeft, [half, 0.0]),
            (SURROUND_71, SideRight, [0.0, half]),
            (SURROUND_71, FrontCenter, [half, half]),
            (&[FrontLeft, FrontRight, BackCenter], BackCenter, [half, half]),
        ] {
            assert_eq!(single(layout, speaker, STEREO), folded, "{speaker:?} of {layout:?}");
        }
    }

    #[test]
    fn mono_spreads_at_constant_power_and_folds_back() {
        let mut stereo = [0.0; 4];
        map(MONO, STEREO).apply(&[0.25, -0.5], &mut stereo);
        golden::assert_close(&stereo, &[0.176_776_7, 0.176_776_7, -0.353_553_38, -0.353_553_38], 1e-7);
        let mut mono = [0.0; 2];
        map(STEREO, MONO).apply(&stereo, &mut mono);
        golden::assert_close(&mono, &[0.25, -0.5], 1e-7);
    }

    #[test]
    fn the_low_frequency_channel_stays_out_of_a_mono_mix() {
        assert_eq!(single(SURROUND_51, LowFrequency, MONO), [0.0]);
    }
}
