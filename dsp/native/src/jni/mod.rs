// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

mod channel_map;
mod failure;
mod format;
mod image;
mod loudness;
mod mixer;
mod source_analysis;
mod stage;

pub use failure::Failure;
use std::ffi::c_void;
use std::marker::PhantomData;
use std::ops::Range;
use std::ptr::NonNull;

const SLOTS_BEFORE_DIRECT_BUFFER_ADDRESS: usize = 230;

#[derive(Clone, Copy)]
#[repr(transparent)]
pub struct JObject(*mut c_void);

#[repr(transparent)]
pub struct Buffer<'call>(JObject, PhantomData<&'call mut [u8]>);

impl Buffer<'_> {
    const fn into_object(self) -> JObject {
        self.0
    }
}

#[repr(transparent)]
pub struct Env(&'static FunctionTable);

#[repr(C)]
struct FunctionTable {
    earlier_slots: [*const c_void; SLOTS_BEFORE_DIRECT_BUFFER_ADDRESS],
    get_direct_buffer_address: unsafe extern "system" fn(&Env, JObject) -> *mut c_void,
    get_direct_buffer_capacity: unsafe extern "system" fn(&Env, JObject) -> i64,
}

pub trait Element: Copy {}

impl Element for i16 {}
impl Element for i32 {}
impl Element for f32 {}
impl Element for f64 {}

impl Env {
    pub fn elements<'call, T: Element>(&self, buffer: Buffer<'call>) -> Result<&'call mut [T], Failure> {
        let mut elements = self.region(buffer)?;
        Ok(unsafe { elements.as_mut() })
    }

    pub fn input_and_output<'call, T: Element, U: Element>(
        &self,
        input: Buffer<'call>,
        output: Buffer<'call>,
    ) -> Result<(&'call [T], &'call mut [U]), Failure> {
        let input = self.region::<T>(input)?;
        let mut output = self.region::<U>(output)?;
        if overlap(input, output) {
            Err(Failure::Overlapping)
        } else {
            Ok(unsafe { (input.as_ref(), output.as_mut()) })
        }
    }

    fn region<T: Element>(&self, buffer: Buffer) -> Result<NonNull<[T]>, Failure> {
        let object = buffer.into_object();
        let capacity = unsafe { (self.0.get_direct_buffer_capacity)(self, object) };
        let bytes = usize::try_from(capacity).map_err(|_| Failure::NotDirect)?;
        if bytes == 0 {
            return Ok(NonNull::slice_from_raw_parts(NonNull::dangling(), 0));
        }
        let address = unsafe { (self.0.get_direct_buffer_address)(self, object) };
        elements_at(NonNull::new(address).ok_or(Failure::NotDirect)?, bytes)
    }
}

fn elements_at<T>(address: NonNull<c_void>, bytes: usize) -> Result<NonNull<[T]>, Failure> {
    let start = address.cast::<T>();
    if !bytes.is_multiple_of(size_of::<T>()) {
        Err(Failure::PartialElement)
    } else if !start.is_aligned() {
        Err(Failure::Misaligned)
    } else {
        Ok(NonNull::slice_from_raw_parts(start, bytes / size_of::<T>()))
    }
}

fn byte_range<T>(region: NonNull<[T]>) -> Range<usize> {
    let start = region.cast::<u8>().addr().get();
    start..start + region.len() * size_of::<T>()
}

fn overlap<T, U>(first: NonNull<[T]>, second: NonNull<[U]>) -> bool {
    let (first, second) = (byte_range(first), byte_range(second));
    first.start < second.end && second.start < first.end
}

pub fn leading<T>(elements: &mut [T], count: usize) -> Result<&mut [T], Failure> {
    elements.get_mut(..count).ok_or(Failure::TooShort)
}

pub fn count(value: i32) -> Result<usize, Failure> {
    usize::try_from(value).map_err(|_| Failure::NegativeCount)
}

pub fn long_count(value: i64) -> Result<usize, Failure> {
    usize::try_from(value).map_err(|_| Failure::NegativeCount)
}

pub fn status(result: Result<(), Failure>) -> i32 {
    result.map_or_else(Failure::code, |()| 0)
}

pub fn count_or_failure(result: Result<usize, Failure>) -> i32 {
    result.and_then(|count| i32::try_from(count).map_err(|_| Failure::CountOutOfRange)).unwrap_or_else(Failure::code)
}

pub fn created<T>(result: Result<T, Failure>) -> i64 {
    result.and_then(Handle::<T>::create).unwrap_or_else(|failure| i64::from(failure.code()))
}

#[repr(transparent)]
pub struct Handle<'call, T>(i64, PhantomData<&'call mut T>);

impl<'call, T> Handle<'call, T> {
    fn create(value: T) -> Result<i64, Failure> {
        let pointer = Box::into_raw(Box::new(value));
        i64::try_from(pointer.expose_provenance()).map_err(|_| {
            drop(unsafe { Box::from_raw(pointer) });
            Failure::HandleOutOfRange
        })
    }

    pub fn object(self) -> Result<&'call mut T, Failure> {
        let pointer = self.pointer().ok_or(Failure::Released)?;
        Ok(unsafe { &mut *pointer.as_ptr() })
    }

    pub fn release(self) {
        if let Some(pointer) = self.pointer() {
            drop(unsafe { Box::from_raw(pointer.as_ptr()) });
        }
    }

    fn pointer(&self) -> Option<NonNull<T>> {
        NonNull::new(std::ptr::with_exposed_provenance_mut(usize::try_from(self.0).ok()?))
    }
}

#[cfg(test)]
mod tests {
    use super::{Failure, Handle, elements_at, overlap};
    use std::ffi::c_void;
    use std::marker::PhantomData;
    use std::ptr::NonNull;

    fn start_of(samples: &[i16]) -> NonNull<c_void> {
        NonNull::from(samples).cast()
    }

    #[test]
    fn whole_aligned_samples_are_read() {
        let samples = [1_i16, 2, 3];
        assert_eq!(elements_at::<i16>(start_of(&samples), 6).map(NonNull::len), Ok(3));
    }

    #[test]
    fn partial_sample_is_refused() {
        let samples = [1_i16, 2];
        assert_eq!(elements_at::<i16>(start_of(&samples), 3), Err(Failure::PartialElement));
    }

    #[test]
    fn start_inside_a_sample_is_refused() {
        let samples = [1_i16, 2];
        let inside = NonNull::new(start_of(&samples).as_ptr().wrapping_byte_add(1)).unwrap();
        assert_eq!(elements_at::<i16>(inside, 2), Err(Failure::Misaligned));
    }

    #[test]
    fn regions_sharing_a_byte_overlap_and_neighbours_do_not() {
        let samples = [0_i16; 8];
        let region = |first: usize, count: usize| NonNull::from(&samples[first..first + count]);
        assert!(overlap(region(0, 4), region(3, 2)));
        assert!(!overlap(region(0, 4), region(4, 4)));
    }

    #[test]
    fn released_handle_refuses_access() {
        let address = Handle::<u32>::create(7_u32).unwrap();
        assert_eq!(Handle::<u32>(address, PhantomData).object().copied(), Ok(7));
        Handle::<u32>(address, PhantomData).release();
        assert_eq!(Handle::<u32>(0, PhantomData).object().copied(), Err(Failure::Released));
    }

    #[test]
    fn a_failure_code_is_no_handle() {
        let code = super::created::<u32>(Err(Failure::RatioOutOfRange));
        assert_eq!(Handle::<u32>(code, PhantomData).object().copied(), Err(Failure::Released));
    }
}
