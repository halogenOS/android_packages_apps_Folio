// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

pub mod channel_map;
pub mod ducking;
pub mod format;
pub mod history;
pub mod loudness;
pub mod mixer;
pub mod resampler;
pub mod rms;
pub mod samples;
pub mod source_clock;
pub mod speaker;
pub mod time_stretch;
pub mod waveform;

use format::ChannelCount;
use history::History;

pub trait Stage {
    fn channels(&self) -> usize;

    fn push(&mut self, samples: &[f32]);

    fn end(&mut self);

    fn pull(&mut self, output: &mut [f32]) -> usize;
}

pub struct Passthrough {
    queued: History,
}

impl Passthrough {
    pub const fn new(channels: ChannelCount) -> Self {
        Self { queued: History::new(channels, 0) }
    }
}

impl Stage for Passthrough {
    fn channels(&self) -> usize {
        self.queued.channels()
    }

    fn push(&mut self, samples: &[f32]) {
        self.queued.append(samples);
    }

    fn end(&mut self) {}

    fn pull(&mut self, output: &mut [f32]) -> usize {
        let frames = self.queued.copy_leading(output);
        self.queued.discard_before(self.queued.start() + frames);
        frames
    }
}
