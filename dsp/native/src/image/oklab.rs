// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

use super::argb::Argb;
use std::sync::LazyLock;

const CHANNEL_SCALE: f64 = 255.0;
const GAMUT_TOLERANCE: f64 = 1e-7;
const GAMUT_SEARCH_STEPS: usize = 12;

static LINEAR: LazyLock<Vec<f64>> =
    LazyLock::new(|| (0..=u8::MAX).map(|code| linear_of(f64::from(code) / CHANNEL_SCALE)).collect());

static ENCODING_THRESHOLDS: LazyLock<Vec<(f64, u8)>> =
    LazyLock::new(|| (1..=u8::MAX).map(|code| (linear_of((f64::from(code) - 0.5) / CHANNEL_SCALE), code)).collect());

fn linear_of(encoded: f64) -> f64 {
    if encoded <= 0.040_45 { encoded / 12.92 } else { ((encoded + 0.055) / 1.055).powf(2.4) }
}

fn encode(linear: f64) -> u8 {
    let reached = ENCODING_THRESHOLDS.partition_point(|(threshold, _)| *threshold <= linear);
    ENCODING_THRESHOLDS[..reached].last().map_or(0, |(_, code)| *code)
}

#[derive(Clone, Copy, Debug, Default, PartialEq)]
pub struct Lab {
    pub lightness: f64,
    pub a: f64,
    pub b: f64,
}

impl Lab {
    pub fn of(argb: Argb) -> Self {
        let [red, green, blue] = argb.rgb().map(|channel| LINEAR[usize::from(channel)]);
        let l = (0.412_221_470_8 * red + 0.536_332_536_3 * green + 0.051_445_992_9 * blue).cbrt();
        let m = (0.211_903_498_2 * red + 0.680_699_545_1 * green + 0.107_396_956_6 * blue).cbrt();
        let s = (0.088_302_461_9 * red + 0.281_718_837_6 * green + 0.629_978_700_5 * blue).cbrt();
        Self {
            lightness: 0.210_454_255_3 * l + 0.793_617_785 * m - 0.004_072_046_8 * s,
            a: 1.977_998_495_1 * l - 2.428_592_205 * m + 0.450_593_709_9 * s,
            b: 0.025_904_037_1 * l + 0.782_771_766_2 * m - 0.808_675_766 * s,
        }
    }

    pub fn scaled(self, chroma: f64) -> Self {
        Self { lightness: self.lightness, a: self.a * chroma, b: self.b * chroma }
    }

    pub fn to_argb(self, alpha: u8) -> Argb {
        let target = Self { lightness: self.lightness.clamp(0.0, 1.0), ..self };
        let rgb = if target.lightness <= 0.0 {
            [0; 3]
        } else if target.lightness >= 1.0 {
            [u8::MAX; 3]
        } else {
            target.scaled(target.chroma_in_gamut()).linear_rgb().map(encode)
        };
        Argb::from_parts(alpha, rgb)
    }

    fn chroma_in_gamut(self) -> f64 {
        if self.in_gamut() {
            return 1.0;
        }
        let (mut lower, mut upper) = (0.0, 1.0);
        for _ in 0..GAMUT_SEARCH_STEPS {
            let middle = f64::midpoint(lower, upper);
            if self.scaled(middle).in_gamut() {
                lower = middle;
            } else {
                upper = middle;
            }
        }
        lower
    }

    fn linear_rgb(self) -> [f64; 3] {
        let l = (self.lightness + 0.396_337_777_4 * self.a + 0.215_803_757_3 * self.b).powi(3);
        let m = (self.lightness - 0.105_561_345_8 * self.a - 0.063_854_172_8 * self.b).powi(3);
        let s = (self.lightness - 0.089_484_177_5 * self.a - 1.291_485_548 * self.b).powi(3);
        [
            4.076_741_662_1 * l - 3.307_711_591_3 * m + 0.230_969_929_2 * s,
            -1.268_438_004_6 * l + 2.609_757_401_1 * m - 0.341_319_396_5 * s,
            -0.004_196_086_3 * l - 0.703_418_614_7 * m + 1.707_614_701 * s,
        ]
    }

    fn in_gamut(self) -> bool {
        self.linear_rgb().iter().all(|channel| (-GAMUT_TOLERANCE..=1.0 + GAMUT_TOLERANCE).contains(channel))
    }
}

pub fn shift_lightness(argb: Argb, amount: f64) -> Argb {
    let lab = Lab::of(argb);
    Lab { lightness: lab.lightness + amount, ..lab }.to_argb(argb.alpha())
}

#[cfg(test)]
mod tests {
    use super::{Lab, shift_lightness};
    use crate::golden::{self, assert_pixels_close, oklab as expected};
    use crate::image::argb::Argb;

    #[test]
    fn primaries_match_the_published_oklab_coordinates() {
        let published = [
            (0xffff_0000, [0.627_955, 0.224_863, 0.125_846]),
            (0xff00_ff00, [0.866_440, -0.233_888, 0.179_498]),
            (0xff00_00ff, [0.452_014, -0.032_457, -0.311_528]),
        ];
        for (argb, coordinates) in published {
            let lab = Lab::of(Argb::from_bits(argb));
            golden::assert_close_f64(&[lab.lightness, lab.a, lab.b], &coordinates, 2e-6);
        }
    }

    #[test]
    fn components_and_lightness_shifts_match_the_prototype() {
        let pixels = golden::noise_pixels(50, 64);
        let components: Vec<f64> = pixels
            .iter()
            .flat_map(|pixel| {
                let lab = Lab::of(*pixel);
                [lab.lightness, lab.a, lab.b]
            })
            .collect();
        golden::assert_close_f64(&components, &golden::doubles(&expected::COMPONENTS), 1e-12);
        let shifted: Vec<Argb> = [-0.3, -0.05, 0.07, 0.4]
            .iter()
            .flat_map(|amount: &f32| pixels.iter().map(move |pixel| shift_lightness(*pixel, f64::from(*amount))))
            .collect();
        assert_pixels_close(&shifted, &expected::LIGHTNESS_SHIFTS);
    }

    #[test]
    fn the_lightness_ends_are_neutral_and_keep_alpha() {
        assert_eq!(shift_lightness(Argb::from_bits(0x5510_2030), -0.5), Argb::from_bits(0x5500_0000));
        assert_eq!(shift_lightness(Argb::from_bits(0x55d0_e0f0), 0.5), Argb::from_bits(0x55ff_ffff));
    }

    #[test]
    fn grays_stay_gray_when_their_lightness_moves() {
        for channel in 0..=u8::MAX {
            let gray = Argb::from_parts(0x7f, [channel; 3]);
            for amount in [-0.2, 0.2] {
                let shifted = shift_lightness(gray, amount);
                let [red, green, blue] = shifted.rgb();
                assert_eq!((shifted.alpha(), red, green), (0x7f, green, blue));
            }
        }
    }
}
