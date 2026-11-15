// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

use super::adjustment::{Adjustment, Amounts};
use super::argb::Argb;
use super::oklab::{Lab, shift_lightness};
use super::raster::RasterMut;

include!(concat!(env!("OUT_DIR"), "/filter_style.rs"));

const VIBRANCE_CHROMA: f64 = 0.3;
const EXPOSURE_STOPS_PER_UNIT: f64 = 2.0 / 3.0;
const SHADOW_LIFT: f64 = 0.32;
const HIGHLIGHT_LIFT: f64 = 0.28;
const BRILLIANCE_SHADOW_LIFT: f64 = 0.2;
const BRILLIANCE_HIGHLIGHT_CUT: f64 = 0.12;
const CONTRAST_GAIN: f64 = 0.65;
const MIDDLE_GREY: f64 = 0.5;
const BLACK_POINT_DEPTH: f64 = 0.25;
const VIGNETTE_DEPTH: f64 = 0.4;
const VIGNETTE_INNER_RADIUS_SQUARED: f64 = 0.15;
const VIGNETTE_FALLOFF: f64 = 1.85;
pub const TINT_SHIFT: f64 = 0.035;
pub const WARMTH_SHIFT: f64 = 0.045;
const COLOUR_SHIFT_FLOOR: f64 = 0.2;
const COLOUR_SHIFT_SLOPE: f64 = 0.8;

struct Look {
    lightness_pivot: f64,
    lightness_slope: f64,
    chroma_change: f64,
    warmth_shift: f64,
}

const UNCHANGED_LOOK: Look = Look { lightness_pivot: 0.0, lightness_slope: 1.0, chroma_change: 0.0, warmth_shift: 0.0 };

#[derive(Clone, Copy, Debug, Default, PartialEq)]
pub struct Tone {
    pub exposure: f64,
    pub brilliance: f64,
    pub highlights: f64,
    pub shadows: f64,
    pub contrast: f64,
    pub black_point: f64,
    pub saturation: f64,
    pub vibrance: f64,
    pub warmth: f64,
    pub tint: f64,
    pub vignette: f64,
}

impl Tone {
    pub const fn of(amounts: &Amounts) -> Self {
        Self {
            exposure: amounts.get(Adjustment::Exposure),
            brilliance: amounts.get(Adjustment::Brilliance),
            highlights: amounts.get(Adjustment::Highlights),
            shadows: amounts.get(Adjustment::Shadows),
            contrast: amounts.get(Adjustment::Contrast),
            black_point: amounts.get(Adjustment::BlackPoint),
            saturation: amounts.get(Adjustment::Saturation),
            vibrance: amounts.get(Adjustment::Vibrance),
            warmth: amounts.get(Adjustment::Warmth),
            tint: amounts.get(Adjustment::Tint),
            vignette: amounts.get(Adjustment::Vignette),
        }
    }
}

impl FilterStyle {
    const fn look(self) -> Look {
        match self {
            Self::Original => UNCHANGED_LOOK,
            Self::Vivid => Look { lightness_pivot: 0.5, lightness_slope: 1.15, chroma_change: 0.3, ..UNCHANGED_LOOK },
            Self::Warm => Look { warmth_shift: 0.035, ..UNCHANGED_LOOK },
            Self::Cool => Look { warmth_shift: -0.035, ..UNCHANGED_LOOK },
            Self::Monochrome => Look { chroma_change: -1.0, ..UNCHANGED_LOOK },
            Self::Faded => Look { lightness_pivot: 0.6, lightness_slope: 0.75, chroma_change: -0.35, ..UNCHANGED_LOOK },
        }
    }

    fn apply(self, lab: Lab, strength: f64) -> Lab {
        let look = self.look();
        let target = look.lightness_pivot + (lab.lightness - look.lightness_pivot) * look.lightness_slope;
        let lightness = lab.lightness + (target - lab.lightness) * strength;
        Lab { lightness, b: lab.b + look.warmth_shift * strength, ..lab }.scaled(1.0 + look.chroma_change * strength)
    }
}

#[derive(Clone, Copy, Debug, PartialEq)]
pub struct Filter {
    pub style: FilterStyle,
    pub strength: f64,
}

pub enum ToneTransform {
    Unchanged,
    LightnessShift(f64),
    Full { tone: Tone, brightness: f64, exposure_gain: f64, filter: Filter },
}

impl ToneTransform {
    pub fn new(tone: Tone, brightness: f64, filter: Filter) -> Self {
        if tone != Tone::default() || filter.style != FilterStyle::Original {
            let filter = Filter { strength: filter.strength.clamp(0.0, 1.0), ..filter };
            let exposure_gain = 2.0_f64.powf(tone.exposure * EXPOSURE_STOPS_PER_UNIT);
            Self::Full { tone, brightness, exposure_gain, filter }
        } else if brightness == 0.0 {
            Self::Unchanged
        } else {
            Self::LightnessShift(brightness)
        }
    }

    pub fn apply(&self, image: &mut RasterMut) {
        let (width, height) = (image.size().width(), image.size().height());
        match *self {
            Self::Unchanged => {}
            Self::LightnessShift(amount) => {
                for pixel in image.pixels_mut() {
                    *pixel = shift_lightness(*pixel, amount);
                }
            }
            Self::Full { tone, brightness, exposure_gain, filter } => {
                for (y, row) in (0..height).zip(image.rows_mut()) {
                    let vertical = centred(y, height);
                    for (x, pixel) in (0..width).zip(row) {
                        let radius_squared = centred(x, width).powi(2) + vertical.powi(2);
                        let edge =
                            ((radius_squared - VIGNETTE_INNER_RADIUS_SQUARED) / VIGNETTE_FALLOFF).clamp(0.0, 1.0);
                        *pixel = toned(*pixel, tone, brightness, exposure_gain, filter, edge * edge);
                    }
                }
            }
        }
    }
}

fn centred(position: u32, length: u32) -> f64 {
    (f64::from(position) + 0.5) / f64::from(length) * 2.0 - 1.0
}

fn toned(argb: Argb, tone: Tone, brightness: f64, exposure_gain: f64, filter: Filter, edge: f64) -> Argb {
    let original = Lab::of(argb);
    let shadow_weight = (1.0 - original.lightness).powi(3);
    let highlight_weight = original.lightness.powi(3);
    let mut light = original.lightness * exposure_gain;
    light += tone.shadows * SHADOW_LIFT * shadow_weight + tone.highlights * HIGHLIGHT_LIFT * highlight_weight;
    light += tone.brilliance * (BRILLIANCE_SHADOW_LIFT * shadow_weight - BRILLIANCE_HIGHLIGHT_CUT * highlight_weight);
    light = MIDDLE_GREY + (light - MIDDLE_GREY) * (1.0 + tone.contrast * CONTRAST_GAIN);
    light -= tone.black_point * BLACK_POINT_DEPTH * (1.0 - original.lightness).powi(4);
    light += brightness;
    light -= tone.vignette * edge * VIGNETTE_DEPTH;
    let chroma = original.a.hypot(original.b);
    let scale = (1.0 + tone.saturation) * (1.0 + tone.vibrance * (1.0 - (chroma / VIBRANCE_CHROMA).clamp(0.0, 1.0)));
    let colour_shift_weight = COLOUR_SHIFT_FLOOR + original.lightness * COLOUR_SHIFT_SLOPE;
    let tinted = Lab {
        lightness: light,
        a: original.a * scale + tone.tint * TINT_SHIFT * colour_shift_weight,
        b: original.b * scale + tone.warmth * WARMTH_SHIFT * colour_shift_weight,
    };
    filter.style.apply(tinted, filter.strength).to_argb(argb.alpha())
}

#[cfg(test)]
mod tests {
    use super::{Filter, FilterStyle, Tone, ToneTransform};
    use crate::golden::{self, assert_pixels_close, tone as expected};
    use crate::image::argb::Argb;
    use crate::image::oklab::Lab;
    use crate::image::raster::{RasterMut, Size};

    const ORIGINAL: Filter = Filter { style: FilterStyle::Original, strength: 1.0 };

    fn size() -> Size {
        Size::new(16, 12).unwrap()
    }

    fn toned(tone: Tone, brightness: f32, filter: Filter) -> Vec<Argb> {
        let mut pixels = golden::noise_pixels(60, size().pixels());
        let mut image = RasterMut::new(&mut pixels, size()).unwrap();
        ToneTransform::new(tone, f64::from(brightness), filter).apply(&mut image);
        pixels
    }

    fn look(style: FilterStyle, strength: f32) -> Filter {
        Filter { style, strength: f64::from(strength) }
    }

    fn amount(value: f32) -> f64 {
        f64::from(value)
    }

    #[test]
    fn every_adjustment_and_look_matches_the_prototype() {
        let none = Tone::default();
        assert_pixels_close(&toned(none, 0.12, ORIGINAL), &expected::BRIGHTNESS);
        let punchy = Tone {
            exposure: amount(0.4),
            contrast: amount(0.3),
            saturation: amount(0.5),
            warmth: amount(-0.4),
            ..none
        };
        assert_pixels_close(&toned(punchy, 0.0, ORIGINAL), &expected::EXPOSURE_CONTRAST_SATURATION_WARMTH);
        let ranges = Tone {
            shadows: amount(0.6),
            highlights: amount(-0.5),
            brilliance: amount(0.4),
            black_point: amount(0.3),
            vibrance: amount(0.7),
            tint: amount(0.3),
            vignette: amount(0.8),
            ..none
        };
        assert_pixels_close(&toned(ranges, 0.0, look(FilterStyle::Vivid, 0.7)), &expected::RANGES_VIVID);
        assert_pixels_close(&toned(none, 0.0, look(FilterStyle::Monochrome, 1.0)), &expected::MONOCHROME);
        let darker = Tone { exposure: amount(-0.3), ..none };
        assert_pixels_close(&toned(darker, -0.1, look(FilterStyle::Faded, 0.5)), &expected::FADED_DARKER);
        assert_pixels_close(&toned(none, 0.0, look(FilterStyle::Warm, 1.0)), &expected::WARM);
        let vignette = Tone { vignette: 1.0, ..none };
        assert_pixels_close(&toned(vignette, 0.05, look(FilterStyle::Cool, 0.4)), &expected::COOL_VIGNETTE);
    }

    #[test]
    fn no_change_leaves_pixels_untouched_and_zero_strength_keeps_them() {
        let input = golden::noise_pixels(60, size().pixels());
        assert_eq!(toned(Tone::default(), 0.0, ORIGINAL), input);
        assert_eq!(toned(Tone::default(), 0.0, look(FilterStyle::Vivid, 0.0)), input);
    }

    #[test]
    fn monochrome_removes_chroma() {
        for pixel in toned(Tone::default(), 0.0, look(FilterStyle::Monochrome, 1.0)) {
            let lab = Lab::of(pixel);
            assert!(lab.a.hypot(lab.b) < 0.002, "{pixel:?} keeps chroma");
        }
    }
}
