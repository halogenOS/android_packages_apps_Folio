// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

use super::adjustment::{Adjustment, Amounts};
use super::oklab::Lab;
use super::raster::RasterMut;
use std::ops::Range;

const PER_MILLE: u64 = 1_000;
const FINE_RADIUS_PER_MILLE: u64 = 2;
const FINE_RADIUS_LIMIT: u8 = 12;
const BROAD_RADIUS_PER_MILLE: u64 = 15;
const BROAD_RADIUS_LIMIT: u8 = 64;
const DENOISE_REACH: f64 = 0.08;
const NOISE_REDUCTION_GAIN: f64 = 0.8;
const SHARPNESS_GAIN: f64 = 0.8;
const DEFINITION_GAIN: f64 = 0.6;

#[derive(Clone, Copy, Debug, Default, PartialEq)]
pub struct Detail {
    pub sharpness: f64,
    pub definition: f64,
    pub noise_reduction: f64,
}

impl Detail {
    pub const fn of(amounts: &Amounts) -> Self {
        Self {
            sharpness: amounts.get(Adjustment::Sharpness),
            definition: amounts.get(Adjustment::Definition),
            noise_reduction: amounts.get(Adjustment::NoiseReduction),
        }
    }
}

fn radius(shorter_side: u32, per_mille: u64, limit: u8) -> u8 {
    let rounded = (u64::from(shorter_side) * per_mille + PER_MILLE / 2) / PER_MILLE;
    u8::try_from(rounded).map_or(limit, |radius| radius.clamp(1, limit))
}

fn reach(distance: usize, radius: u8) -> u8 {
    u8::try_from(distance).map_or(radius, |distance| distance.min(radius))
}

struct LabRows {
    rows: Vec<Lab>,
    width: usize,
    depth: usize,
    converted: usize,
}

impl LabRows {
    fn new(depth: usize, width: usize) -> Self {
        Self { rows: vec![Lab::default(); depth * width], width, depth, converted: 0 }
    }

    fn slot(&self, y: usize) -> Range<usize> {
        let start = y % self.depth * self.width;
        start..start + self.width
    }

    fn convert_through(&mut self, last: usize, image: &RasterMut) {
        while self.converted <= last {
            let slot = self.slot(self.converted);
            for (lab, pixel) in self.rows[slot].iter_mut().zip(image.row(self.converted)) {
                *lab = Lab::of(*pixel);
            }
            self.converted += 1;
        }
    }

    fn row(&self, y: usize) -> &[Lab] {
        &self.rows[self.slot(y)]
    }
}

struct Window {
    radius: u8,
    width: usize,
    means: Vec<f64>,
    sums: Vec<f64>,
    prefix: Vec<f64>,
    loaded: usize,
    count: f64,
}

impl Window {
    fn new(radius: u8, width: usize) -> Self {
        Self {
            radius,
            width,
            means: vec![0.0; (2 * usize::from(radius) + 1) * width],
            sums: vec![0.0; width],
            prefix: vec![0.0; width + 1],
            loaded: 0,
            count: 0.0,
        }
    }

    fn slot(&self, y: usize) -> Range<usize> {
        let start = y % (2 * usize::from(self.radius) + 1) * self.width;
        start..start + self.width
    }

    fn advance(&mut self, y: usize, last_row: usize, labs: &LabRows) {
        if let Some(expired) = y.checked_sub(usize::from(self.radius) + 1) {
            let slot = self.slot(expired);
            self.sums.iter_mut().zip(&self.means[slot]).for_each(|(sum, mean)| *sum -= mean);
            self.count -= 1.0;
        }
        while self.loaded <= (y + usize::from(self.radius)).min(last_row) {
            self.load(labs.row(self.loaded));
            self.loaded += 1;
            self.count += 1.0;
        }
    }

    fn load(&mut self, labs: &[Lab]) {
        for (index, lab) in labs.iter().enumerate() {
            self.prefix[index + 1] = self.prefix[index] + lab.lightness;
        }
        let (radius, width, slot) = (self.radius, self.width, self.slot(self.loaded));
        for (x, (sum, mean)) in self.sums.iter_mut().zip(&mut self.means[slot]).enumerate() {
            let (before, after) = (reach(x, radius), reach(width - 1 - x, radius));
            let (left, right) = (x - usize::from(before), x + usize::from(after) + 1);
            *mean = (self.prefix[right] - self.prefix[left]) / (f64::from(before) + f64::from(after) + 1.0);
            *sum += *mean;
        }
    }

    fn mean(&self, x: usize) -> f64 {
        self.sums[x] / self.count
    }
}

pub fn enhance(image: &mut RasterMut, detail: Detail) {
    let size = image.size();
    let last_row = size.rows() - 1;
    let shorter_side = size.width().min(size.height());
    let mut fine = Window::new(radius(shorter_side, FINE_RADIUS_PER_MILLE, FINE_RADIUS_LIMIT), size.columns());
    let mut broad = (detail.definition > 0.0)
        .then(|| Window::new(radius(shorter_side, BROAD_RADIUS_PER_MILLE, BROAD_RADIUS_LIMIT), size.columns()));
    let lookahead = usize::from(broad.as_ref().map_or(fine.radius, |broad| broad.radius.max(fine.radius)));
    let mut labs = LabRows::new(lookahead + 1, size.columns());
    for y in 0..size.rows() {
        labs.convert_through((y + lookahead).min(last_row), image);
        fine.advance(y, last_row, &labs);
        if let Some(broad) = &mut broad {
            broad.advance(y, last_row, &labs);
        }
        for (x, (pixel, lab)) in image.row_mut(y).iter_mut().zip(labs.row(y)).enumerate() {
            let fine_detail = lab.lightness - fine.mean(x);
            let broad_detail = broad.as_ref().map_or(0.0, |broad| lab.lightness - broad.mean(x));
            let denoise = detail.noise_reduction * (1.0 - fine_detail.abs() / DENOISE_REACH).clamp(0.0, 1.0);
            let lightness = lab.lightness - fine_detail * denoise * NOISE_REDUCTION_GAIN
                + fine_detail * detail.sharpness * SHARPNESS_GAIN
                + broad_detail * detail.definition * DEFINITION_GAIN;
            *pixel = Lab { lightness, ..*lab }.to_argb(pixel.alpha());
        }
    }
}

#[cfg(test)]
mod tests {
    use super::{Detail, enhance, radius};
    use crate::golden::{self, assert_pixels_close, detail as expected};
    use crate::image::argb::Argb;
    use crate::image::raster::{RasterMut, Size};

    const WIDTH: u8 = 128;
    const HEIGHT: u8 = 120;
    const ROWS: [usize; 8] = [0, 1, 2, 59, 60, 117, 118, 119];

    fn size() -> Size {
        Size::new(u32::from(WIDTH), u32::from(HEIGHT)).unwrap()
    }

    fn source() -> Vec<Argb> {
        let noise = golden::noise_pixels(70, size().pixels());
        (0..HEIGHT)
            .flat_map(|y| (0..WIDTH).map(move |x| (x, y)))
            .zip(noise)
            .map(|((x, y), noise)| {
                let [_, noise_red, noise_green, noise_blue] = noise.bits().to_be_bytes();
                let red = (x * 2).saturating_add(noise_blue & 15);
                let green = (y * 2).saturating_add(noise_green & 15);
                Argb::from_parts(u8::MAX, [red, green, noise_red])
            })
            .collect()
    }

    fn enhanced_rows(detail: Detail) -> Vec<Argb> {
        let mut pixels = source();
        enhance(&mut RasterMut::new(&mut pixels, size()).unwrap(), detail);
        let columns = size().columns();
        ROWS.iter().flat_map(|row| pixels[row * columns..][..columns].to_vec()).collect()
    }

    fn amount(value: f32) -> f64 {
        f64::from(value)
    }

    #[test]
    fn sharpness_definition_and_noise_reduction_match_the_prototype() {
        let sharpness = Detail { sharpness: amount(0.8), ..Detail::default() };
        assert_pixels_close(&enhanced_rows(sharpness), &expected::SHARPNESS);
        let broad = Detail { definition: amount(0.6), noise_reduction: amount(0.5), ..Detail::default() };
        assert_pixels_close(&enhanced_rows(broad), &expected::DEFINITION_NOISE_REDUCTION);
        let all = Detail { sharpness: amount(0.4), definition: amount(0.9), noise_reduction: amount(0.3) };
        assert_pixels_close(&enhanced_rows(all), &expected::ALL);
    }

    #[test]
    fn radii_round_the_scaled_side_and_stay_within_their_limits() {
        assert_eq!(radius(120, 15, 64), 2);
        assert_eq!(radius(100, 15, 64), 2);
        assert_eq!(radius(10, 2, 12), 1);
        assert_eq!(radius(100_000, 2, 12), 12);
    }
}
