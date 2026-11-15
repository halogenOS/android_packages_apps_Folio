// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

use super::argb::Argb;
use super::raster::{Raster, RasterMut};
use crate::numeric::{nearest, round_half_up};

const DEGENERATE_SCALE: f64 = 1e-12;

#[derive(Clone, Copy, Debug, PartialEq)]
pub struct Homography([[f64; 3]; 3]);

impl Homography {
    pub fn from_row_major(values: [f64; 9]) -> Self {
        Self(std::array::from_fn(|row| std::array::from_fn(|column| values[row * 3 + column])))
    }

    pub fn map(&self, x: f64, y: f64) -> Option<(f64, f64)> {
        let [across, down, depth] = self.0.map(|[from_x, from_y, offset]| from_x * x + from_y * y + offset);
        (depth.abs() > DEGENERATE_SCALE).then(|| (across / depth, down / depth))
    }

    fn footprint(&self, x: f64, y: f64, centre: (f64, f64)) -> f64 {
        let step = |neighbour: Option<(f64, f64)>| neighbour.map_or(1.0, |(u, v)| (u - centre.0).hypot(v - centre.1));
        step(self.map(x + 1.0, y)).max(step(self.map(x, y + 1.0))).max(1.0)
    }
}

#[derive(Clone)]
struct Taps {
    index: i64,
    position: f64,
    centre: f64,
    reach: f64,
}

impl Taps {
    fn around(centre: f64, reach: f64) -> Option<Self> {
        let position = (centre - reach).floor() + 1.0;
        Some(Self { index: nearest(position)?, position, centre, reach })
    }

    fn total(&self) -> f64 {
        self.clone().map(|(_, weight)| weight).sum()
    }

    fn within(self, length: usize) -> impl Iterator<Item = (usize, f64)> {
        self.filter_map(move |(index, weight)| {
            usize::try_from(index).ok().filter(|index| *index < length).map(|index| (index, weight))
        })
    }
}

impl Iterator for Taps {
    type Item = (i64, f64);

    fn next(&mut self) -> Option<Self::Item> {
        let tap = (self.position <= self.centre + self.reach)
            .then(|| (self.index, 1.0 - (self.position - self.centre).abs() / self.reach));
        self.index += 1;
        self.position += 1.0;
        tap
    }
}

#[derive(Clone, Copy, Default)]
struct Premultiplied {
    alpha: f32,
    colour: [f32; 3],
}

impl Premultiplied {
    fn of(pixel: Argb) -> Self {
        let alpha = f32::from(pixel.alpha());
        Self { alpha, colour: pixel.rgb().map(|channel| alpha * f32::from(channel)) }
    }

    fn mean(texels: impl Iterator<Item = Self>) -> Self {
        let (sum, count) = texels.fold((Self::default(), 0.0), |(sum, count), texel| {
            let colour = std::array::from_fn(|channel| sum.colour[channel] + texel.colour[channel]);
            (Self { alpha: sum.alpha + texel.alpha, colour }, count + 1.0)
        });
        Self { alpha: sum.alpha / count, colour: sum.colour.map(|channel| channel / count) }
    }
}

trait Texels {
    fn columns(&self) -> usize;

    fn rows(&self) -> usize;

    fn texel(&self, column: usize, row: usize) -> Premultiplied;
}

impl Texels for Raster<'_> {
    fn columns(&self) -> usize {
        self.size().columns()
    }

    fn rows(&self) -> usize {
        self.size().rows()
    }

    fn texel(&self, column: usize, row: usize) -> Premultiplied {
        Premultiplied::of(self.pixel(column, row))
    }
}

struct Level {
    texels: Vec<Premultiplied>,
    columns: usize,
    rows: usize,
}

impl Level {
    fn halving(finer: &impl Texels) -> Self {
        let (columns, rows) = (finer.columns().div_ceil(2), finer.rows().div_ceil(2));
        let texels = (0..rows)
            .flat_map(|row| (0..columns).map(move |column| (column, row)))
            .map(|(column, row)| {
                let finer_rows = 2 * row..(2 * row + 2).min(finer.rows());
                Premultiplied::mean(finer_rows.flat_map(|finer_row| {
                    let finer_columns = 2 * column..(2 * column + 2).min(finer.columns());
                    finer_columns.map(move |finer_column| finer.texel(finer_column, finer_row))
                }))
            })
            .collect();
        Self { texels, columns, rows }
    }
}

impl Texels for Level {
    fn columns(&self) -> usize {
        self.columns
    }

    fn rows(&self) -> usize {
        self.rows
    }

    fn texel(&self, column: usize, row: usize) -> Premultiplied {
        self.texels[row * self.columns + column]
    }
}

struct Pyramid<'a> {
    source: &'a Raster<'a>,
    halvings: Vec<Level>,
}

impl<'a> Pyramid<'a> {
    const fn new(source: &'a Raster<'a>) -> Self {
        Self { source, halvings: Vec::new() }
    }

    fn has_halving(&mut self, count: usize) -> bool {
        while self.halvings.len() < count {
            let coarser = match self.halvings.last() {
                Some(level) if level.columns == 1 && level.rows == 1 => return false,
                Some(level) => Level::halving(level),
                None => Level::halving(self.source),
            };
            self.halvings.push(coarser);
        }
        true
    }

    fn sample(&mut self, centre: (f64, f64), footprint: f64) -> Option<Argb> {
        let (mut halvings, mut scale) = (0, 1.0);
        while scale * 2.0 <= footprint && self.has_halving(halvings + 1) {
            halvings += 1;
            scale *= 2.0;
        }
        let centre = ((centre.0 + 0.5) / scale - 0.5, (centre.1 + 0.5) / scale - 0.5);
        match halvings.checked_sub(1) {
            None => filter(self.source, centre, footprint),
            Some(level) => filter(&self.halvings[level], centre, footprint / scale),
        }
    }
}

pub fn warp(source: &Raster, target: &mut RasterMut, output_to_source: &Homography) {
    let widest_reach = f64::from(source.size().width().max(source.size().height()));
    let mut pyramid = Pyramid::new(source);
    for (y, row) in (0_u32..).zip(target.rows_mut()) {
        for (x, pixel) in (0_u32..).zip(row.iter_mut()) {
            let (x, y) = (f64::from(x) + 0.5, f64::from(y) + 0.5);
            *pixel = output_to_source.map(x, y).map_or(Argb::TRANSPARENT, |centre| {
                let footprint = output_to_source.footprint(x, y, centre).min(widest_reach);
                pyramid.sample((centre.0 - 0.5, centre.1 - 0.5), footprint).unwrap_or(Argb::TRANSPARENT)
            });
        }
    }
}

fn filter(texels: &impl Texels, centre: (f64, f64), reach: f64) -> Option<Argb> {
    let (columns, rows) = (Taps::around(centre.0, reach)?, Taps::around(centre.1, reach)?);
    let total = columns.total() * rows.total();
    let mut alpha = 0.0;
    let mut colour = [0.0; 3];
    for (row, row_weight) in rows.within(texels.rows()) {
        for (column, column_weight) in columns.clone().within(texels.columns()) {
            let texel = texels.texel(column, row);
            let weight = row_weight * column_weight;
            alpha += weight * f64::from(texel.alpha);
            for (sum, channel) in colour.iter_mut().zip(texel.colour) {
                *sum += weight * f64::from(channel);
            }
        }
    }
    if alpha > 0.0 { pack(alpha / total, colour.map(|sum| sum / alpha)) } else { Some(Argb::TRANSPARENT) }
}

fn pack(alpha: f64, rgb: [f64; 3]) -> Option<Argb> {
    let code = |value: f64| round_half_up(value).and_then(|value| u8::try_from(value.clamp(0, 255)).ok());
    let [red, green, blue] = rgb.map(code);
    Some(Argb::from_parts(code(alpha)?, [red?, green?, blue?]))
}

#[cfg(test)]
mod tests {
    use super::{Homography, warp};
    use crate::golden::{self, projective as expected};
    use crate::image::argb::Argb;
    use crate::image::raster::{Raster, RasterMut, Size};

    const IDENTITY: [f64; 9] = [1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0];

    fn gradient(width: u8, height: u8) -> Vec<Argb> {
        (0..height).flat_map(|y| (0..width).map(move |x| Argb::from_parts(u8::MAX, [x, y, 0]))).collect()
    }

    fn pixels(bits: &[u32]) -> Vec<Argb> {
        bits.iter().copied().map(Argb::from_bits).collect()
    }

    fn warped(source: &[Argb], width: u32, height: u32, size: (u32, u32), matrix: &Homography) -> Vec<Argb> {
        let target_size = Size::new(size.0, size.1).unwrap();
        let mut target = vec![Argb::TRANSPARENT; target_size.pixels()];
        let source = Raster::new(source, Size::new(width, height).unwrap()).unwrap();
        warp(&source, &mut RasterMut::new(&mut target, target_size).unwrap(), matrix);
        target
    }

    #[test]
    fn the_prototype_geometry_maps_output_points_to_the_same_source_points() {
        for recipe in [&expected::RECIPE_0, &expected::RECIPE_1, &expected::RECIPE_2] {
            let values = golden::doubles(recipe);
            let (width, height) = (values[0], values[1]);
            let to_source = Homography::from_row_major(values[11..20].try_into().unwrap());
            let to_output = Homography::from_row_major(values[2..11].try_into().unwrap());
            for (point, source) in (0_u32..).zip(values[20..].chunks_exact(2)) {
                let x = (f64::from(point % 8) + 0.5) * width / 8.0;
                let y = (f64::from(point / 8) + 0.5) * height / 8.0;
                let (u, v) = to_source.map(x, y).unwrap();
                golden::assert_close_f64(&[u, v], source, 1e-9);
                let (back_x, back_y) = to_output.map(u, v).unwrap();
                golden::assert_close_f64(&[back_x, back_y], &[x, y], 1e-8);
            }
        }
    }

    #[test]
    fn the_identity_copies_every_pixel() {
        let source = golden::noise_pixels(80, 12 * 9);
        assert_eq!(warped(&source, 12, 9, (12, 9), &Homography::from_row_major(IDENTITY)), source);
    }

    #[test]
    fn a_warped_gradient_reads_the_source_where_the_prototype_geometry_points() {
        let values = golden::doubles(&expected::RECIPE_0);
        let to_source = Homography::from_row_major(values[11..20].try_into().unwrap());
        let size = (25, 100);
        let output = warped(&gradient(100, 50), 100, 50, size, &to_source);
        for (index, pixel) in (0_u32..).zip(output) {
            let (x, y) = (f64::from(index % size.0) + 0.5, f64::from(index / size.0) + 0.5);
            let (u, v) = to_source.map(x, y).unwrap();
            let margin = 3.0 * to_source.footprint(x, y, (u, v));
            if (margin..100.0 - margin).contains(&u) && (margin..50.0 - margin).contains(&v) {
                let [red, green, _] = pixel.rgb();
                golden::assert_close_f64(&[f64::from(red), f64::from(green)], &[u - 0.5, v - 0.5], 0.5);
                assert_eq!(pixel.alpha(), u8::MAX);
            }
        }
    }

    #[test]
    fn output_outside_the_source_stays_transparent() {
        let shifted = Homography::from_row_major([1.0, 0.0, 50.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0]);
        assert!(warped(&gradient(8, 8), 8, 8, (4, 4), &shifted).iter().all(|pixel| *pixel == Argb::TRANSPARENT));
    }

    #[test]
    fn a_half_pixel_shift_blends_neighbours_with_premultiplied_alpha() {
        let source = pixels(&[0xff00_00ff, 0x0000_0000]);
        let shifted = Homography::from_row_major([1.0, 0.0, 0.5, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0]);
        assert_eq!(warped(&source, 2, 1, (1, 1), &shifted), pixels(&[0x8000_00ff]));
    }

    #[test]
    fn a_halving_footprint_averages_four_pixels() {
        let source = pixels(&[0xff00_0000, 0xff00_0040, 0xff00_0080, 0xff00_00c0]);
        let halving = Homography::from_row_major([2.0, 0.0, 0.0, 0.0, 2.0, 0.0, 0.0, 0.0, 1.0]);
        let [_, _, blue] = warped(&source, 4, 1, (2, 1), &halving)[0].rgb();
        assert!((0x11..0x50).contains(&blue), "{blue:02x}");
    }

    #[test]
    fn a_strong_reduction_averages_through_the_pyramid() {
        let checkers: Vec<Argb> = (0..64_u8)
            .flat_map(|y| (0..64_u8).map(move |x| Argb::from_parts(u8::MAX, [0, 0, ((x ^ y) & 1) * u8::MAX])))
            .collect();
        let reduction = Homography::from_row_major([32.0, 0.0, 0.0, 0.0, 32.0, 0.0, 0.0, 0.0, 1.0]);
        for pixel in warped(&checkers, 64, 64, (2, 2), &reduction) {
            assert_eq!(pixel, Argb::from_parts(u8::MAX, [0, 0, 128]));
        }
    }
}
