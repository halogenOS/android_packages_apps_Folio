// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

use super::argb::Argb;
use std::num::NonZeroU32;

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Size {
    width: NonZeroU32,
    height: NonZeroU32,
    columns: usize,
    rows: usize,
    pixels: usize,
}

impl Size {
    pub fn new(width: u32, height: u32) -> Option<Self> {
        let (columns, rows) = (usize::try_from(width).ok()?, usize::try_from(height).ok()?);
        Some(Self {
            width: NonZeroU32::new(width)?,
            height: NonZeroU32::new(height)?,
            columns,
            rows,
            pixels: columns.checked_mul(rows)?,
        })
    }

    pub const fn width(self) -> u32 {
        self.width.get()
    }

    pub const fn height(self) -> u32 {
        self.height.get()
    }

    pub const fn columns(self) -> usize {
        self.columns
    }

    pub const fn rows(self) -> usize {
        self.rows
    }

    pub const fn pixels(self) -> usize {
        self.pixels
    }
}

pub struct Raster<'a> {
    pixels: &'a [Argb],
    size: Size,
}

impl<'a> Raster<'a> {
    pub fn new(pixels: &'a [Argb], size: Size) -> Option<Self> {
        Some(Self { pixels: pixels.get(..size.pixels())?, size })
    }

    pub const fn size(&self) -> Size {
        self.size
    }

    pub fn pixel(&self, column: usize, row: usize) -> Argb {
        self.pixels[row * self.size.columns + column]
    }
}

pub struct RasterMut<'a> {
    pixels: &'a mut [Argb],
    size: Size,
}

impl<'a> RasterMut<'a> {
    pub fn new(pixels: &'a mut [Argb], size: Size) -> Option<Self> {
        Some(Self { pixels: pixels.get_mut(..size.pixels())?, size })
    }

    pub const fn size(&self) -> Size {
        self.size
    }

    pub fn pixels_mut(&mut self) -> &mut [Argb] {
        self.pixels
    }

    pub fn row(&self, row: usize) -> &[Argb] {
        &self.pixels[row * self.size.columns..][..self.size.columns]
    }

    pub fn row_mut(&mut self, row: usize) -> &mut [Argb] {
        &mut self.pixels[row * self.size.columns..][..self.size.columns]
    }

    pub fn rows_mut(&mut self) -> impl Iterator<Item = &mut [Argb]> {
        self.pixels.chunks_exact_mut(self.size.columns)
    }
}
