// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

use super::{Buffer, Env, Failure, Handle, JObject, count, created, leading, status};
use crate::audio::format::{ChannelCount, SampleRate};
use crate::audio::rms::RmsBuilder;
use crate::audio::waveform::WaveformBuilder;
use std::num::NonZeroU64;

type WaveformHandle<'call> = Handle<'call, WaveformBuilder>;
type RmsHandle<'call> = Handle<'call, RmsBuilder>;

fn builder_parameters(
    sample_rate: i32,
    channels: i32,
    window_us: i64,
) -> Result<(SampleRate, ChannelCount, NonZeroU64), Failure> {
    let window_us = u64::try_from(window_us).ok().and_then(NonZeroU64::new).ok_or(Failure::WindowOutOfRange)?;
    Ok((SampleRate::try_from(sample_rate)?, ChannelCount::try_from(channels)?, window_us))
}

#[unsafe(export_name = "Java_org_halogenos_apps_folio_dsp_audio_AudioNative_createWaveform")]
extern "system" fn create_waveform(
    _env: &Env,
    _class: JObject,
    sample_rate: i32,
    channels: i32,
    window_us: i64,
) -> i64 {
    created(
        builder_parameters(sample_rate, channels, window_us)
            .map(|(rate, channels, window_us)| WaveformBuilder::new(rate, channels, window_us)),
    )
}

#[unsafe(export_name = "Java_org_halogenos_apps_folio_dsp_audio_AudioNative_appendWaveform")]
extern "system" fn append_waveform(
    env: &Env,
    _class: JObject,
    handle: WaveformHandle,
    samples: Buffer,
    frames: i32,
    start_us: i64,
) -> i32 {
    status(handle.object().and_then(|builder| {
        let samples = leading(env.elements::<f32>(samples)?, count(frames)? * builder.channels())?;
        Ok(builder.append(samples, start_us)?)
    }))
}

#[unsafe(export_name = "Java_org_halogenos_apps_folio_dsp_audio_AudioNative_readWaveform")]
extern "system" fn read_waveform(
    env: &Env,
    _class: JObject,
    handle: WaveformHandle,
    first_window: i32,
    peaks: Buffer,
) -> i32 {
    status(handle.object().and_then(|builder| {
        builder.write(count(first_window)?, env.elements::<i16>(peaks)?);
        Ok(())
    }))
}

#[unsafe(export_name = "Java_org_halogenos_apps_folio_dsp_audio_AudioNative_releaseWaveform")]
extern "system" fn release_waveform(_env: &Env, _class: JObject, handle: WaveformHandle) {
    handle.release();
}

#[unsafe(export_name = "Java_org_halogenos_apps_folio_dsp_audio_AudioNative_createRms")]
extern "system" fn create_rms(_env: &Env, _class: JObject, sample_rate: i32, channels: i32, window_us: i64) -> i64 {
    created(
        builder_parameters(sample_rate, channels, window_us)
            .map(|(rate, channels, window_us)| RmsBuilder::new(rate, channels, window_us)),
    )
}

#[unsafe(export_name = "Java_org_halogenos_apps_folio_dsp_audio_AudioNative_appendRms")]
extern "system" fn append_rms(
    env: &Env,
    _class: JObject,
    handle: RmsHandle,
    samples: Buffer,
    frames: i32,
    start_us: i64,
) -> i32 {
    status(handle.object().and_then(|builder| {
        let samples = leading(env.elements::<f32>(samples)?, count(frames)? * builder.channels())?;
        Ok(builder.append(samples, start_us)?)
    }))
}

#[unsafe(export_name = "Java_org_halogenos_apps_folio_dsp_audio_AudioNative_readRms")]
extern "system" fn read_rms(env: &Env, _class: JObject, handle: RmsHandle, first_window: i32, means: Buffer) -> i32 {
    status(handle.object().and_then(|builder| {
        builder.write(count(first_window)?, env.elements::<f64>(means)?);
        Ok(())
    }))
}

#[unsafe(export_name = "Java_org_halogenos_apps_folio_dsp_audio_AudioNative_releaseRms")]
extern "system" fn release_rms(_env: &Env, _class: JObject, handle: RmsHandle) {
    handle.release();
}
