// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

use super::ducking::{Envelope, Strength, Timing};
use super::format::ChannelCount;
use super::history::History;

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum LaneError {
    Unknown,
    Original,
}

pub struct Mixer {
    timing: Timing,
    channels: ChannelCount,
    original: usize,
    lanes: Vec<Lane>,
    next_frame: usize,
    ended: bool,
}

struct Lane {
    history: History,
    finished: bool,
    ducking: Option<Ducking>,
}

struct Ducking {
    envelope: Envelope,
    gains: History,
}

impl Lane {
    fn available_end(&self, frame: usize) -> Option<usize> {
        if !self.history.is_empty() && frame >= self.history.start() {
            Some(self.history.end())
        } else {
            (!self.finished).then_some(frame)
        }
    }

    fn gain(&self, frame: usize) -> f32 {
        self.ducking.as_ref().and_then(|ducking| ducking.gains.get(frame, 0)).unwrap_or(1.0)
    }

    fn discard_before(&mut self, frame: usize) {
        self.history.discard_before(frame);
        if let Some(ducking) = &mut self.ducking {
            ducking.gains.discard_before(frame);
        }
    }
}

impl Mixer {
    pub fn new(lanes: usize, original: usize, timing: Timing, channels: ChannelCount) -> Result<Self, LaneError> {
        if original < lanes {
            Ok(Self {
                timing,
                channels,
                original,
                lanes: (0..lanes)
                    .map(|_| Lane { history: History::new(channels, 0), finished: false, ducking: None })
                    .collect(),
                next_frame: 0,
                ended: false,
            })
        } else {
            Err(LaneError::Unknown)
        }
    }

    pub fn channels(&self) -> usize {
        self.channels.get()
    }

    pub fn duck(&mut self, lane: usize, strength: Strength) -> Result<(), LaneError> {
        let start = self.lanes[self.original].history.end();
        let (timing, channels) = (self.timing, self.channels);
        let lane = self.ducked_lane(lane)?;
        let ducking = lane.ducking.get_or_insert_with(|| Ducking {
            envelope: Envelope::new(timing, channels, strength),
            gains: History::new(ChannelCount::MONO, start),
        });
        ducking.envelope.set_strength(strength);
        Ok(())
    }

    pub fn stop_ducking(&mut self, lane: usize) -> Result<(), LaneError> {
        self.ducked_lane(lane)?.ducking = None;
        Ok(())
    }

    pub fn push(&mut self, lane: usize, samples: &[f32]) -> Result<(), LaneError> {
        self.lanes.get_mut(lane).ok_or(LaneError::Unknown)?.history.append(samples);
        if lane == self.original {
            let channels = self.channels();
            for ducking in self.lanes.iter_mut().filter_map(|lane| lane.ducking.as_mut()) {
                for frame in samples.chunks_exact(channels) {
                    ducking.gains.append(&[ducking.envelope.follow(frame)]);
                }
            }
        }
        Ok(())
    }

    pub fn end_lane(&mut self, lane: usize) -> Result<(), LaneError> {
        self.lanes.get_mut(lane).ok_or(LaneError::Unknown)?.finished = true;
        Ok(())
    }

    pub const fn end(&mut self) {
        self.ended = true;
    }

    pub fn pull(&mut self, output: &mut [f32]) -> usize {
        let start = self.next_frame;
        let end = if self.ended {
            self.lanes.iter().map(|lane| lane.history.end()).max()
        } else {
            self.lanes.iter().filter_map(|lane| lane.available_end(start)).min()
        };
        let frames = end.unwrap_or(start).saturating_sub(start).min(output.len() / self.channels());
        for (offset, frame) in output.chunks_exact_mut(self.channels()).take(frames).enumerate() {
            for (channel, sample) in frame.iter_mut().enumerate() {
                *sample = self
                    .lanes
                    .iter()
                    .map(|lane| lane.history.sample(start + offset, channel) * lane.gain(start + offset))
                    .sum();
            }
        }
        self.next_frame += frames;
        self.lanes.iter_mut().for_each(|lane| lane.discard_before(start + frames));
        frames
    }

    fn ducked_lane(&mut self, lane: usize) -> Result<&mut Lane, LaneError> {
        if lane == self.original {
            Err(LaneError::Original)
        } else {
            self.lanes.get_mut(lane).ok_or(LaneError::Unknown)
        }
    }
}

#[cfg(test)]
mod tests {
    use super::{LaneError, Mixer};
    use crate::audio::ducking::{Strength, Timing};
    use crate::golden::{self, mixer as expected};

    fn mixer(lanes: usize, sample_rate: u32, channels: u16) -> Mixer {
        let timing = Timing::new(golden::rate(sample_rate)).unwrap();
        Mixer::new(lanes, 0, timing, golden::channels(channels)).unwrap()
    }

    fn drain(mixer: &mut Mixer, output: &mut Vec<f32>) {
        let mut block = vec![0.0; 64 * mixer.channels()];
        loop {
            let frames = mixer.pull(&mut block);
            output.extend_from_slice(&block[..frames * mixer.channels()]);
            if frames == 0 {
                break;
            }
        }
    }

    fn mixed(mut mixer: Mixer, lanes: &[Vec<f32>], finished_early: Option<usize>, chunk_frames: usize) -> Vec<f32> {
        let chunk = chunk_frames * mixer.channels();
        let mut output = Vec::new();
        for index in 0..lanes.iter().map(|lane| lane.len().div_ceil(chunk)).max().unwrap() {
            for (lane, samples) in lanes.iter().enumerate() {
                if let Some(block) = samples.chunks(chunk).nth(index) {
                    mixer.push(lane, block).unwrap();
                    drain(&mut mixer, &mut output);
                }
                if finished_early == Some(lane) && index + 1 == samples.len().div_ceil(chunk) {
                    mixer.end_lane(lane).unwrap();
                }
            }
        }
        mixer.end();
        drain(&mut mixer, &mut output);
        output
    }

    #[test]
    fn ducked_lanes_match_the_prototype_for_any_chunking() {
        let lanes = [
            golden::scaled(&golden::noise(18, 1_200), 0.5),
            golden::scaled(&golden::noise(19, 900), 0.3),
            golden::tone(golden::TONE_440_48K, 0.4, 1_200),
        ];
        let ducked = || {
            let mut mixer = mixer(3, 48_000, 1);
            mixer.duck(2, Strength::per_mille(600).unwrap()).unwrap();
            mixer
        };
        let output = mixed(ducked(), &lanes, Some(1), 300);
        golden::assert_close(&output, &golden::floats(&expected::DUCKED_THREE_LANES), 1e-6);
        assert_eq!(output, mixed(ducked(), &lanes, Some(1), 77));
    }

    #[test]
    fn fully_ducked_stereo_matches_the_prototype() {
        let lanes = [
            golden::interleave(&[
                golden::tone(golden::TONE_997_44K, 0.6, 600),
                golden::scaled(&golden::noise(20, 600), 0.2),
            ]),
            golden::interleave(&[
                golden::scaled(&golden::noise(21, 800), 0.4),
                golden::scaled(&golden::noise(22, 800), 0.4),
            ]),
        ];
        let mut mixer = mixer(2, 44_100, 2);
        mixer.duck(1, Strength::per_mille(1_000).unwrap()).unwrap();
        let output = mixed(mixer, &lanes, None, 300);
        golden::assert_close(&output, &golden::floats(&expected::FULLY_DUCKED_STEREO), 1e-6);
    }

    #[test]
    fn lanes_are_summed_in_their_fixed_order() {
        let output = mixed(mixer(3, 48_000, 1), &[vec![1e20], vec![-1e20], vec![1.0]], None, 1);
        assert_eq!(output, vec![1.0]);
    }

    #[test]
    fn a_finished_lane_lets_the_other_lane_continue() {
        let mut mixer = mixer(2, 48_000, 1);
        let mut output = Vec::new();
        mixer.push(0, &[1.0, 2.0]).unwrap();
        mixer.end_lane(1).unwrap();
        mixer.push(0, &[3.0, 4.0]).unwrap();
        drain(&mut mixer, &mut output);
        assert_eq!(output, vec![1.0, 2.0, 3.0, 4.0]);
    }

    #[test]
    fn the_original_lane_and_missing_lanes_cannot_be_ducked() {
        let mut mixer = mixer(2, 48_000, 1);
        let strength = Strength::per_mille(500).unwrap();
        assert_eq!(mixer.duck(0, strength), Err(LaneError::Original));
        assert_eq!(mixer.duck(2, strength), Err(LaneError::Unknown));
    }
}
