// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

#![deny(
    warnings,
    clippy::all,
    clippy::pedantic,
    clippy::as_conversions,
    clippy::let_underscore_must_use,
    unsafe_op_in_unsafe_fn,
    unused_results
)]

mod audio;
#[cfg(test)]
mod golden;
mod image;
mod jni;
mod numeric;
