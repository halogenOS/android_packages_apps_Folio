// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

use super::adjustment::Adjustment;
use super::oklab::Lab;
use super::raster::Raster;
use super::tone::{TINT_SHIFT, WARMTH_SHIFT};

const BUCKETS: u8 = 100;
const SAMPLES_PER_SHORT_SIDE: usize = 64;
const OPAQUE_ALPHA: u8 = 128;
const MEDIAN: f64 = 0.5;
const SHADOW_PERCENTILE: f64 = 0.1;
const HIGHLIGHT_PERCENTILE: f64 = 0.9;
const TARGET_MEDIAN: f64 = 0.6;
const MEDIAN_CORRECTION: f64 = 1.8;
const EXPOSURE_LIMIT: f64 = 0.5;
const TARGET_SHADOW: f64 = 0.22;
const SHADOW_CORRECTION: f64 = 2.0;
const SHADOW_LIMIT: f64 = 0.45;
const TARGET_HIGHLIGHT: f64 = 0.88;
const HIGHLIGHT_CORRECTION: f64 = 1.5;
const HIGHLIGHT_LIMIT: f64 = 0.4;
const ESTIMATED_VIBRANCE: f64 = 0.12;
const CAST_CORRECTION: f64 = 0.15;
const CAST_LIMIT: f64 = 0.2;

struct Histogram {
    bounds: Vec<f64>,
    counts: Vec<f64>,
    total: f64,
}

impl Histogram {
    fn new() -> Self {
        let bounds = (1..=BUCKETS).map(f64::from).collect();
        Self { bounds, counts: vec![0.0; usize::from(BUCKETS) + 1], total: 0.0 }
    }

    fn add(&mut self, lightness: f64) {
        let scaled = lightness * f64::from(BUCKETS);
        self.counts[self.bounds.partition_point(|bound| *bound <= scaled)] += 1.0;
        self.total += 1.0;
    }

    fn percentile(&self, fraction: f64) -> f64 {
        let mut reached = 0.0;
        (0..=BUCKETS)
            .zip(&self.counts)
            .find(|(_, count)| {
                reached += *count;
                reached >= self.total * fraction
            })
            .map_or(1.0, |(bucket, _)| f64::from(bucket) / f64::from(BUCKETS))
    }
}

pub fn estimate(image: &Raster) -> Option<[(Adjustment, f64); 6]> {
    let size = image.size();
    let step = (size.columns().min(size.rows()) / SAMPLES_PER_SHORT_SIDE).max(1);
    let mut histogram = Histogram::new();
    let (mut a, mut b) = (0.0, 0.0);
    for row in (0..size.rows()).step_by(step) {
        for column in (0..size.columns()).step_by(step) {
            let pixel = image.pixel(column, row);
            if pixel.alpha() >= OPAQUE_ALPHA {
                let lab = Lab::of(pixel);
                histogram.add(lab.lightness);
                a += lab.a;
                b += lab.b;
            }
        }
    }
    let count = (histogram.total > 0.0).then_some(histogram.total)?;
    let correction = |target: f64, percentile: f64, gain: f64| (target - histogram.percentile(percentile)) * gain;
    let cast = |mean: f64, shift: f64| (-mean / shift * CAST_CORRECTION).clamp(-CAST_LIMIT, CAST_LIMIT);
    Some([
        (
            Adjustment::Exposure,
            correction(TARGET_MEDIAN, MEDIAN, MEDIAN_CORRECTION).clamp(-EXPOSURE_LIMIT, EXPOSURE_LIMIT),
        ),
        (Adjustment::Shadows, correction(TARGET_SHADOW, SHADOW_PERCENTILE, SHADOW_CORRECTION).clamp(0.0, SHADOW_LIMIT)),
        (
            Adjustment::Highlights,
            correction(TARGET_HIGHLIGHT, HIGHLIGHT_PERCENTILE, HIGHLIGHT_CORRECTION).clamp(-HIGHLIGHT_LIMIT, 0.0),
        ),
        (Adjustment::Vibrance, ESTIMATED_VIBRANCE),
        (Adjustment::Warmth, cast(b / count, WARMTH_SHIFT)),
        (Adjustment::Tint, cast(a / count, TINT_SHIFT)),
    ])
}

#[cfg(test)]
mod tests {
    use super::estimate;
    use crate::image::adjustment::Adjustment;
    use crate::image::argb::Argb;
    use crate::image::raster::{Raster, Size};

    fn estimated(pixel: Argb, side: u32) -> Option<Vec<(Adjustment, f64)>> {
        let image_size = Size::new(side, side).unwrap();
        let pixels = vec![pixel; image_size.pixels()];
        estimate(&Raster::new(&pixels, image_size).unwrap()).map(Vec::from)
    }

    #[test]
    fn a_dark_grey_image_gets_the_full_exposure_and_the_fixed_vibrance() {
        let amounts = estimated(Argb::from_parts(u8::MAX, [0x20; 3]), 8).unwrap();
        let amount = |wanted: Adjustment| amounts.iter().find(|(adjustment, _)| *adjustment == wanted).unwrap().1;
        assert!((amount(Adjustment::Exposure) - 0.5).abs() < 1e-12);
        assert!((amount(Adjustment::Vibrance) - 0.12).abs() < 1e-12);
        assert!(amount(Adjustment::Warmth).abs() < 1e-3 && amount(Adjustment::Tint).abs() < 1e-3);
    }

    #[test]
    fn an_image_without_opaque_pixels_gives_no_estimate() {
        assert_eq!(estimated(Argb::TRANSPARENT, 2), None);
    }
}
