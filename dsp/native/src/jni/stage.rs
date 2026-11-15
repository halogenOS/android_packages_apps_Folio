// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

use super::{Buffer, Env, Failure, Handle, JObject, count, count_or_failure, created, leading, long_count, status};
use crate::audio::Stage;
use crate::audio::format::{ChannelCount, SampleRate};
use crate::audio::resampler::{Ratio, converter};
use crate::audio::time_stretch::{Speed, pitch_keeping_stretch, speed_change};

type StageHandle<'call> = Handle<'call, Box<dyn Stage>>;

#[unsafe(export_name = "Java_org_halogenos_apps_folio_dsp_audio_AudioNative_createResampler")]
extern "system" fn create_resampler(
    _env: &Env,
    _class: JObject,
    input_rate: i32,
    output_rate: i32,
    channels: i32,
    start_frame: i64,
) -> i64 {
    created(resampler(input_rate, output_rate, channels, start_frame))
}

fn resampler(input_rate: i32, output_rate: i32, channels: i32, start_frame: i64) -> Result<Box<dyn Stage>, Failure> {
    let (input, output) = (SampleRate::try_from(input_rate)?, SampleRate::try_from(output_rate)?);
    let ratio = Ratio::new(input.hertz(), output.hertz()).ok_or(Failure::RatioOutOfRange)?;
    converter(ratio, ChannelCount::try_from(channels)?, long_count(start_frame)?).ok_or(Failure::CountOutOfRange)
}

#[unsafe(export_name = "Java_org_halogenos_apps_folio_dsp_audio_AudioNative_createSpeedChange")]
extern "system" fn create_speed_change(
    _env: &Env,
    _class: JObject,
    played_percent: i32,
    normal_percent: i32,
    channels: i32,
    start_frame: i64,
    output_frames: i64,
) -> i64 {
    created(change_speed(played_percent, normal_percent, channels, start_frame, output_frames))
}

fn change_speed(
    played_percent: i32,
    normal_percent: i32,
    channels: i32,
    start_frame: i64,
    output_frames: i64,
) -> Result<Box<dyn Stage>, Failure> {
    let speed = speed(played_percent, normal_percent)?;
    let channels = ChannelCount::try_from(channels)?;
    Ok(speed_change(speed, channels, long_count(start_frame)?, long_count(output_frames)?)?)
}

#[unsafe(export_name = "Java_org_halogenos_apps_folio_dsp_audio_AudioNative_createPitchKeepingStretch")]
extern "system" fn create_pitch_keeping_stretch(
    _env: &Env,
    _class: JObject,
    sample_rate: i32,
    played_percent: i32,
    normal_percent: i32,
    channels: i32,
    output_frames: i64,
) -> i64 {
    created(stretch(sample_rate, played_percent, normal_percent, channels, output_frames))
}

fn stretch(
    sample_rate: i32,
    played_percent: i32,
    normal_percent: i32,
    channels: i32,
    output_frames: i64,
) -> Result<Box<dyn Stage>, Failure> {
    let (sample_rate, speed) = (SampleRate::try_from(sample_rate)?, speed(played_percent, normal_percent)?);
    let channels = ChannelCount::try_from(channels)?;
    Ok(pitch_keeping_stretch(sample_rate, speed, channels, long_count(output_frames)?)?)
}

fn speed(played_percent: i32, normal_percent: i32) -> Result<Speed, Failure> {
    let played = u32::try_from(played_percent).map_err(|_| Failure::RatioOutOfRange)?;
    let normal = u32::try_from(normal_percent).map_err(|_| Failure::RatioOutOfRange)?;
    Speed::of(played, normal).ok_or(Failure::RatioOutOfRange)
}

#[unsafe(export_name = "Java_org_halogenos_apps_folio_dsp_audio_AudioNative_pushStage")]
extern "system" fn push_stage(env: &Env, _class: JObject, handle: StageHandle, samples: Buffer, frames: i32) -> i32 {
    status(push(env, handle, samples, frames))
}

fn push(env: &Env, handle: StageHandle, samples: Buffer, frames: i32) -> Result<(), Failure> {
    let stage = handle.object()?;
    let samples = leading(env.elements::<f32>(samples)?, count(frames)? * stage.channels())?;
    stage.push(samples);
    Ok(())
}

#[unsafe(export_name = "Java_org_halogenos_apps_folio_dsp_audio_AudioNative_endStage")]
extern "system" fn end_stage(_env: &Env, _class: JObject, handle: StageHandle) -> i32 {
    status(handle.object().map(|stage| stage.end()))
}

#[unsafe(export_name = "Java_org_halogenos_apps_folio_dsp_audio_AudioNative_pullStage")]
extern "system" fn pull_stage(env: &Env, _class: JObject, handle: StageHandle, samples: Buffer) -> i32 {
    count_or_failure(pull(env, handle, samples))
}

fn pull(env: &Env, handle: StageHandle, samples: Buffer) -> Result<usize, Failure> {
    let stage = handle.object()?;
    let output = env.elements::<f32>(samples)?;
    let whole_frames = output.len() / stage.channels() * stage.channels();
    Ok(stage.pull(&mut output[..whole_frames]))
}

#[unsafe(export_name = "Java_org_halogenos_apps_folio_dsp_audio_AudioNative_releaseStage")]
extern "system" fn release_stage(_env: &Env, _class: JObject, handle: StageHandle) {
    handle.release();
}
