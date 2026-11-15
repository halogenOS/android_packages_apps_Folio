// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

const TWO_POW_23: u32 = 1 << 23;
const TWO_POW_23_AS_FLOAT: f32 = 8_388_608.0;
const ONE_AND_A_HALF_TIMES_TWO_POW_52: f64 = 6_755_399_441_055_744.0;
const TWO_POW_51: f64 = 2_251_799_813_685_248.0;

pub fn f32_from(value: u32) -> Option<f32> {
    (value < TWO_POW_23).then(|| f32::from_bits(TWO_POW_23_AS_FLOAT.to_bits() | value) - TWO_POW_23_AS_FLOAT)
}

pub fn nearest(value: f64) -> Option<i64> {
    (value.abs() < TWO_POW_51).then(|| {
        (value + ONE_AND_A_HALF_TIMES_TWO_POW_52)
            .to_bits()
            .wrapping_sub(ONE_AND_A_HALF_TIMES_TWO_POW_52.to_bits())
            .cast_signed()
    })
}

pub fn floor(value: f64) -> Option<i64> {
    nearest(value.floor())
}

pub fn round_half_up(value: f64) -> Option<i64> {
    floor(value + 0.5)
}

#[cfg(test)]
mod tests {
    use super::{f32_from, floor, nearest, round_half_up};

    #[test]
    fn integers_below_two_to_the_23_become_exact_floats() {
        assert_eq!(f32_from(0), Some(0.0));
        assert_eq!(f32_from(48_000), Some(48_000.0));
        assert_eq!(f32_from(8_388_607), Some(8_388_607.0));
        assert_eq!(f32_from(8_388_608), None);
    }

    #[test]
    fn nearest_rounds_ties_to_even_on_both_signs() {
        assert_eq!(nearest(2.5), Some(2));
        assert_eq!(nearest(3.5), Some(4));
        assert_eq!(nearest(-2.5), Some(-2));
        assert_eq!(nearest(-7.25), Some(-7));
    }

    #[test]
    fn floor_and_half_up_rounding_follow_their_names() {
        assert_eq!(floor(-0.5), Some(-1));
        assert_eq!(floor(1.999), Some(1));
        assert_eq!(round_half_up(2.5), Some(3));
        assert_eq!(round_half_up(-2.5), Some(-2));
    }

    #[test]
    fn values_beyond_exact_integers_or_not_finite_have_no_integer() {
        assert_eq!(nearest(4.0e15), None);
        assert_eq!(nearest(f64::NAN), None);
        assert_eq!(floor(f64::NEG_INFINITY), None);
    }
}
