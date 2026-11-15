// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum SampleError {
    NonFinite,
}

pub fn finite(samples: &[f32]) -> Result<&[f32], SampleError> {
    if samples.iter().all(|sample| sample.is_finite()) { Ok(samples) } else { Err(SampleError::NonFinite) }
}
