// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

include!(concat!(env!("OUT_DIR"), "/adjustment.rs"));

#[derive(Clone, Copy, Debug, PartialEq)]
pub struct Amounts([f64; Adjustment::COUNT]);

impl Amounts {
    pub fn of(values: &[f32; Adjustment::COUNT]) -> Self {
        Self(values.map(f64::from))
    }

    pub const fn get(&self, adjustment: Adjustment) -> f64 {
        self.0[adjustment.index()]
    }
}
