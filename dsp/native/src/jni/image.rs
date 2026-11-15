// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

use super::{Buffer, Element, Env, Failure, JObject, status};
use crate::image::adjustment::{Adjustment, Amounts};
use crate::image::argb::Argb;
use crate::image::detail::{Detail, enhance};
use crate::image::estimate::estimate;
use crate::image::raster::{Raster, RasterMut, Size};
use crate::image::tone::{Filter, FilterStyle, Tone, ToneTransform};
use crate::image::warp::{Homography, warp};

impl Element for Argb {}

fn size(width: i32, height: i32) -> Result<Size, Failure> {
    let (width, height) = (u32::try_from(width), u32::try_from(height));
    width.ok().zip(height.ok()).and_then(|(width, height)| Size::new(width, height)).ok_or(Failure::SizeOutOfRange)
}

fn raster_mut(pixels: &mut [Argb], size: Size) -> Result<RasterMut<'_>, Failure> {
    RasterMut::new(pixels, size).ok_or(Failure::TooShort)
}

fn amounts(env: &Env, buffer: Buffer) -> Result<Amounts, Failure> {
    let values = env.elements::<f32>(buffer)?;
    let values = values.get(..Adjustment::COUNT).and_then(|values| values.try_into().ok()).ok_or(Failure::TooShort)?;
    Ok(Amounts::of(values))
}

#[unsafe(export_name = "Java_org_halogenos_apps_folio_dsp_image_ImageNative_adjustTone")]
extern "system" fn adjust_tone(
    env: &Env,
    _class: JObject,
    pixels: Buffer,
    width: i32,
    height: i32,
    amounts: Buffer,
    filter_style: i32,
    filter_strength: f32,
) -> i32 {
    status(tone(env, (pixels, width, height), amounts, filter_style, filter_strength))
}

fn tone(
    env: &Env,
    pixels: (Buffer, i32, i32),
    amounts: Buffer,
    filter_style: i32,
    filter_strength: f32,
) -> Result<(), Failure> {
    let amounts = self::amounts(env, amounts)?;
    let style = FilterStyle::of(filter_style).ok_or(Failure::UnknownFilterStyle)?;
    let filter = Filter { style, strength: f64::from(filter_strength) };
    let transform = ToneTransform::new(Tone::of(&amounts), amounts.get(Adjustment::Brightness), filter);
    let size = size(pixels.1, pixels.2)?;
    transform.apply(&mut raster_mut(env.elements(pixels.0)?, size)?);
    Ok(())
}

#[unsafe(export_name = "Java_org_halogenos_apps_folio_dsp_image_ImageNative_enhanceDetail")]
extern "system" fn enhance_detail(
    env: &Env,
    _class: JObject,
    pixels: Buffer,
    width: i32,
    height: i32,
    amounts: Buffer,
) -> i32 {
    status(self::amounts(env, amounts).and_then(|amounts| {
        let size = size(width, height)?;
        enhance(&mut raster_mut(env.elements(pixels)?, size)?, Detail::of(&amounts));
        Ok(())
    }))
}

#[unsafe(export_name = "Java_org_halogenos_apps_folio_dsp_image_ImageNative_warp")]
extern "system" fn warp_image(
    env: &Env,
    _class: JObject,
    source: Buffer,
    source_width: i32,
    source_height: i32,
    target: Buffer,
    target_width: i32,
    target_height: i32,
    matrix: Buffer,
) -> i32 {
    status(warp_pixels(env, (source, source_width, source_height), (target, target_width, target_height), matrix))
}

fn warp_pixels(
    env: &Env,
    source: (Buffer, i32, i32),
    target: (Buffer, i32, i32),
    matrix: Buffer,
) -> Result<(), Failure> {
    let output_to_source = Homography::from_row_major(
        env.elements::<f64>(matrix)?.get(..9).and_then(|values| values.try_into().ok()).ok_or(Failure::TooShort)?,
    );
    let (source_size, target_size) = (size(source.1, source.2)?, size(target.1, target.2)?);
    let (source_pixels, target_pixels) = env.input_and_output::<Argb, Argb>(source.0, target.0)?;
    let source = Raster::new(source_pixels, source_size).ok_or(Failure::TooShort)?;
    warp(&source, &mut raster_mut(target_pixels, target_size)?, &output_to_source);
    Ok(())
}

#[unsafe(export_name = "Java_org_halogenos_apps_folio_dsp_image_ImageNative_estimateColor")]
extern "system" fn estimate_color(
    env: &Env,
    _class: JObject,
    pixels: Buffer,
    width: i32,
    height: i32,
    amounts: Buffer,
) -> i32 {
    status(estimated(env, (pixels, width, height), amounts))
}

fn estimated(env: &Env, (pixels, width, height): (Buffer, i32, i32), amounts: Buffer) -> Result<(), Failure> {
    let size = size(width, height)?;
    let (pixels, amounts) = env.input_and_output::<Argb, f64>(pixels, amounts)?;
    let image = Raster::new(pixels, size).ok_or(Failure::TooShort)?;
    let amounts = amounts.get_mut(..Adjustment::COUNT).ok_or(Failure::TooShort)?;
    for (adjustment, amount) in estimate(&image).ok_or(Failure::NothingOpaque)? {
        amounts[adjustment.index()] = amount;
    }
    Ok(())
}
