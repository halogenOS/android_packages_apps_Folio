// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

use super::{Buffer, Env, Failure, Handle, JObject, count, created, leading, status};
use crate::audio::format::SampleRate;
use crate::audio::loudness::LoudnessMeter;

type MeterHandle<'call> = Handle<'call, LoudnessMeter>;

#[unsafe(export_name = "Java_org_halogenos_apps_folio_dsp_audio_AudioNative_createLoudnessMeter")]
extern "system" fn create_loudness_meter(env: &Env, _class: JObject, sample_rate: i32, speakers: Buffer) -> i64 {
    created(meter(env, sample_rate, speakers))
}

fn meter(env: &Env, sample_rate: i32, speakers: Buffer) -> Result<LoudnessMeter, Failure> {
    Ok(LoudnessMeter::new(SampleRate::try_from(sample_rate)?, &env.layout(speakers)?))
}

#[unsafe(export_name = "Java_org_halogenos_apps_folio_dsp_audio_AudioNative_appendLoudness")]
extern "system" fn append_loudness(
    env: &Env,
    _class: JObject,
    handle: MeterHandle,
    samples: Buffer,
    frames: i32,
) -> i32 {
    status(append(env, handle, samples, frames))
}

fn append(env: &Env, handle: MeterHandle, samples: Buffer, frames: i32) -> Result<(), Failure> {
    let meter = handle.object()?;
    Ok(meter.append(leading(env.elements::<f32>(samples)?, count(frames)? * meter.channels())?)?)
}

#[unsafe(export_name = "Java_org_halogenos_apps_folio_dsp_audio_AudioNative_integratedLoudness")]
extern "system" fn integrated_loudness(env: &Env, _class: JObject, handle: MeterHandle, lufs: Buffer) -> i32 {
    status(integrated(env, handle, lufs))
}

fn integrated(env: &Env, handle: MeterHandle, lufs: Buffer) -> Result<(), Failure> {
    let integrated = handle.object()?.integrated_lufs().ok_or(Failure::Ungated)?;
    leading(env.elements::<f64>(lufs)?, 1)?.copy_from_slice(&[integrated]);
    Ok(())
}

#[unsafe(export_name = "Java_org_halogenos_apps_folio_dsp_audio_AudioNative_samplePeak")]
extern "system" fn sample_peak(env: &Env, _class: JObject, handle: MeterHandle, peak: Buffer) -> i32 {
    status(peak_of(env, handle, peak))
}

fn peak_of(env: &Env, handle: MeterHandle, peak: Buffer) -> Result<(), Failure> {
    let sample_peak = handle.object()?.sample_peak();
    leading(env.elements::<f32>(peak)?, 1)?.copy_from_slice(&[sample_peak]);
    Ok(())
}

#[unsafe(export_name = "Java_org_halogenos_apps_folio_dsp_audio_AudioNative_releaseLoudnessMeter")]
extern "system" fn release_loudness_meter(_env: &Env, _class: JObject, handle: MeterHandle) {
    handle.release();
}
