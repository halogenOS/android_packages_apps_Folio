// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

use super::{Buffer, Env, Failure, Handle, JObject, count, created, status};
use crate::audio::channel_map::ChannelMap;

type MapHandle<'call> = Handle<'call, ChannelMap>;

#[unsafe(export_name = "Java_org_halogenos_apps_folio_dsp_audio_AudioNative_createChannelMap")]
extern "system" fn create_channel_map(env: &Env, _class: JObject, inputs: Buffer, outputs: Buffer) -> i64 {
    created(channel_map(env, inputs, outputs))
}

fn channel_map(env: &Env, inputs: Buffer, outputs: Buffer) -> Result<ChannelMap, Failure> {
    Ok(ChannelMap::new(&env.layout(inputs)?, &env.layout(outputs)?))
}

#[unsafe(export_name = "Java_org_halogenos_apps_folio_dsp_audio_AudioNative_mapChannels")]
extern "system" fn map_channels(
    env: &Env,
    _class: JObject,
    handle: MapHandle,
    input: Buffer,
    output: Buffer,
    frames: i32,
) -> i32 {
    status(map(env, handle, input, output, frames))
}

fn map(env: &Env, handle: MapHandle, input: Buffer, output: Buffer, frames: i32) -> Result<(), Failure> {
    let map = handle.object()?;
    let frames = count(frames)?;
    let (input, output) = env.input_and_output::<f32, f32>(input, output)?;
    let input = input.get(..frames * map.inputs()).ok_or(Failure::TooShort)?;
    let output = output.get_mut(..frames * map.outputs()).ok_or(Failure::TooShort)?;
    map.apply(input, output);
    Ok(())
}

#[unsafe(export_name = "Java_org_halogenos_apps_folio_dsp_audio_AudioNative_releaseChannelMap")]
extern "system" fn release_channel_map(_env: &Env, _class: JObject, handle: MapHandle) {
    handle.release();
}
