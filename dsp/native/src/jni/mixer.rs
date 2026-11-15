// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

use super::{Buffer, Env, Failure, Handle, JObject, count, count_or_failure, created, leading, status};
use crate::audio::ducking::{Strength, Timing};
use crate::audio::format::{ChannelCount, SampleRate};
use crate::audio::mixer::Mixer;

type MixerHandle<'call> = Handle<'call, Mixer>;

fn lane(index: i32) -> Result<usize, Failure> {
    usize::try_from(index).map_err(|_| Failure::UnknownLane)
}

#[unsafe(export_name = "Java_org_halogenos_apps_folio_dsp_audio_AudioNative_createMixer")]
extern "system" fn create_mixer(
    _env: &Env,
    _class: JObject,
    lanes: i32,
    original_lane: i32,
    sample_rate: i32,
    channels: i32,
) -> i64 {
    created(mixer(lanes, original_lane, sample_rate, channels))
}

fn mixer(lanes: i32, original_lane: i32, sample_rate: i32, channels: i32) -> Result<Mixer, Failure> {
    let timing = Timing::new(SampleRate::try_from(sample_rate)?).ok_or(Failure::SampleRateOutOfRange)?;
    let lanes = usize::try_from(lanes).map_err(|_| Failure::NegativeCount)?;
    Ok(Mixer::new(lanes, lane(original_lane)?, timing, ChannelCount::try_from(channels)?)?)
}

#[unsafe(export_name = "Java_org_halogenos_apps_folio_dsp_audio_AudioNative_duckLane")]
extern "system" fn duck_lane(_env: &Env, _class: JObject, handle: MixerHandle, index: i32, per_mille: i32) -> i32 {
    status(duck(handle, index, per_mille))
}

fn duck(handle: MixerHandle, index: i32, per_mille: i32) -> Result<(), Failure> {
    let strength = u16::try_from(per_mille).ok().and_then(Strength::per_mille).ok_or(Failure::StrengthOutOfRange)?;
    Ok(handle.object()?.duck(lane(index)?, strength)?)
}

#[unsafe(export_name = "Java_org_halogenos_apps_folio_dsp_audio_AudioNative_stopDucking")]
extern "system" fn stop_ducking(_env: &Env, _class: JObject, handle: MixerHandle, index: i32) -> i32 {
    status(lane(index).and_then(|lane| Ok(handle.object()?.stop_ducking(lane)?)))
}

#[unsafe(export_name = "Java_org_halogenos_apps_folio_dsp_audio_AudioNative_pushLane")]
extern "system" fn push_lane(
    env: &Env,
    _class: JObject,
    handle: MixerHandle,
    index: i32,
    samples: Buffer,
    frames: i32,
) -> i32 {
    status(push(env, handle, index, samples, frames))
}

fn push(env: &Env, handle: MixerHandle, index: i32, samples: Buffer, frames: i32) -> Result<(), Failure> {
    let mixer = handle.object()?;
    let samples = leading(env.elements::<f32>(samples)?, count(frames)? * mixer.channels())?;
    Ok(mixer.push(lane(index)?, samples)?)
}

#[unsafe(export_name = "Java_org_halogenos_apps_folio_dsp_audio_AudioNative_endLane")]
extern "system" fn end_lane(_env: &Env, _class: JObject, handle: MixerHandle, index: i32) -> i32 {
    status(lane(index).and_then(|lane| Ok(handle.object()?.end_lane(lane)?)))
}

#[unsafe(export_name = "Java_org_halogenos_apps_folio_dsp_audio_AudioNative_endMixer")]
extern "system" fn end_mixer(_env: &Env, _class: JObject, handle: MixerHandle) -> i32 {
    status(handle.object().map(Mixer::end))
}

#[unsafe(export_name = "Java_org_halogenos_apps_folio_dsp_audio_AudioNative_pullMixer")]
extern "system" fn pull_mixer(env: &Env, _class: JObject, handle: MixerHandle, samples: Buffer) -> i32 {
    count_or_failure(pull(env, handle, samples))
}

fn pull(env: &Env, handle: MixerHandle, samples: Buffer) -> Result<usize, Failure> {
    let mixer = handle.object()?;
    Ok(mixer.pull(env.elements::<f32>(samples)?))
}

#[unsafe(export_name = "Java_org_halogenos_apps_folio_dsp_audio_AudioNative_releaseMixer")]
extern "system" fn release_mixer(_env: &Env, _class: JObject, handle: MixerHandle) {
    handle.release();
}
