// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

use super::format::ChannelCount;

pub struct History {
    channels: ChannelCount,
    start: usize,
    samples: Vec<f32>,
}

impl History {
    pub const fn new(channels: ChannelCount, start: usize) -> Self {
        Self { channels, start, samples: Vec::new() }
    }

    pub fn channels(&self) -> usize {
        self.channels.get()
    }

    pub const fn start(&self) -> usize {
        self.start
    }

    pub fn end(&self) -> usize {
        self.start + self.samples.len() / self.channels()
    }

    pub const fn is_empty(&self) -> bool {
        self.samples.is_empty()
    }

    pub fn append(&mut self, samples: &[f32]) {
        self.samples.extend_from_slice(samples);
    }

    pub fn get(&self, frame: usize, channel: usize) -> Option<f32> {
        let offset = frame.checked_sub(self.start)?;
        self.samples.get(offset * self.channels() + channel).copied()
    }

    pub fn sample(&self, frame: usize, channel: usize) -> f32 {
        self.get(frame, channel).unwrap_or(0.0)
    }

    pub fn copy_leading(&self, output: &mut [f32]) -> usize {
        let channels = self.channels();
        let count = output.len().min(self.samples.len()) / channels * channels;
        output[..count].copy_from_slice(&self.samples[..count]);
        count / channels
    }

    pub fn discard_before(&mut self, frame: usize) {
        let channels = self.channels();
        let frames = frame.saturating_sub(self.start).min(self.samples.len() / channels);
        drop(self.samples.drain(..frames * channels));
        self.start += frames;
    }
}

#[cfg(test)]
mod tests {
    use super::History;
    use crate::golden;

    #[test]
    fn frames_outside_the_kept_range_read_as_silence() {
        let mut history = History::new(golden::channels(2), 10);
        history.append(&[1.0, 2.0, 3.0, 4.0]);
        assert_eq!((history.sample(9, 0), history.sample(11, 1), history.sample(12, 0)), (0.0, 4.0, 0.0));
        assert_eq!(history.get(10, 1), Some(2.0));
    }

    #[test]
    fn discarding_moves_the_start_and_keeps_later_frames() {
        let mut history = History::new(golden::channels(1), 0);
        history.append(&[1.0, 2.0, 3.0]);
        history.discard_before(2);
        assert_eq!((history.start(), history.end(), history.sample(2, 0)), (2, 3, 3.0));
        history.discard_before(9);
        assert_eq!((history.start(), history.end()), (3, 3));
    }
}
