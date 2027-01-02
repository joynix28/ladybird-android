/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

//! The inverse hyperbolic functions for f64, which LLVM libc does not have yet.
//!
//! Their definitions subtract numbers that are nearly equal where the result is small, which leaves few correct digits. So each of
//! them is written in terms of log1p() here, with an argument that is as exact as the input.

use super::{log, log1p};
use core::f64::consts::LN_2;

/// From here on, x * x + 1 and x * x - 1 are both x * x in a f64, and the square of a number this large is still finite.
const LARGE: f64 = (1u64 << 28) as f64;

/// Below this, the next term of the series of each function is too small to change the result, which is the argument itself.
const SMALL: f64 = 1.0 / LARGE;

/// The number whose hyperbolic cosine is `x`, which there is none of below 1.
///
/// With t = x - 1, x + sqrt(x² - 1) is 1 + t + sqrt(t (t + 2)).
pub fn acosh(x: f64) -> f64 {
    if x.is_nan() || x < 1.0 {
        return f64::NAN;
    }
    if x > LARGE {
        return log(x) + LN_2;
    }
    let t = x - 1.0;
    log1p(t + (t * (t + 2.0)).sqrt())
}

/// The number whose hyperbolic sine is `x`.
///
/// For a positive x, x + sqrt(x² + 1) is 1 + x + x² / (1 + sqrt(x² + 1)). The function is odd.
pub fn asinh(x: f64) -> f64 {
    let magnitude = x.abs();
    // This keeps the sign of zero, and NaN.
    if magnitude < SMALL || !x.is_finite() {
        return x;
    }
    let result = if magnitude > LARGE {
        log(magnitude) + LN_2
    } else {
        let square = magnitude * magnitude;
        log1p(magnitude + square / (1.0 + (square + 1.0).sqrt()))
    };
    result.copysign(x)
}

/// The number whose hyperbolic tangent is `x`, which there is none of beyond 1 and -1.
///
/// For a positive x, (1 + x) / (1 - x) is 1 + 2x / (1 - x). The function is odd.
pub fn atanh(x: f64) -> f64 {
    let magnitude = x.abs();
    if x.is_nan() || magnitude > 1.0 {
        return f64::NAN;
    }
    if magnitude < SMALL {
        return x;
    }
    if magnitude == 1.0 {
        return f64::INFINITY.copysign(x);
    }
    (0.5 * log1p(2.0 * magnitude / (1.0 - magnitude))).copysign(x)
}

#[cfg(test)]
mod tests {
    use super::*;

    /// How many numbers of a f64 there are between two results.
    fn distance(a: f64, b: f64) -> u64 {
        a.to_bits().abs_diff(b.to_bits())
    }

    /// Values from a library that computes with 200 bits, each rounded to the closest f64.
    #[test]
    fn known_values() {
        for (x, expected) in ACOSH {
            assert!(distance(acosh(x), expected) <= 2, "acosh({x})");
        }
        for (x, expected) in ASINH {
            assert!(distance(asinh(x), expected) <= 2, "asinh({x})");
            assert_eq!(asinh(-x).to_bits(), (-asinh(x)).to_bits());
        }
        for (x, expected) in ATANH {
            assert!(distance(atanh(x), expected) <= 2, "atanh({x})");
            assert_eq!(atanh(-x).to_bits(), (-atanh(x)).to_bits());
        }
    }

    #[test]
    fn edges() {
        assert!(acosh(0.5).is_nan() && acosh(f64::NAN).is_nan() && acosh(f64::NEG_INFINITY).is_nan());
        assert_eq!(acosh(1.0).to_bits(), 0.0f64.to_bits());
        assert_eq!(acosh(f64::INFINITY), f64::INFINITY);
        assert_eq!(asinh(-0.0).to_bits(), (-0.0f64).to_bits());
        assert_eq!(asinh(f64::NEG_INFINITY), f64::NEG_INFINITY);
        assert!(asinh(f64::NAN).is_nan());
        assert_eq!(atanh(-0.0).to_bits(), (-0.0f64).to_bits());
        assert_eq!(atanh(1.0), f64::INFINITY);
        assert_eq!(atanh(-1.0), f64::NEG_INFINITY);
        assert!(atanh(1.5).is_nan() && atanh(f64::NAN).is_nan());
    }

    const ACOSH: [(f64, f64); 11] = [
        (1.0000001, 0.0004472135919037347),
        (1.001, 0.04471763360830685),
        (1.25, 0.6931471805599453),
        (1.999, 1.3163803541092536),
        (2.0, 1.3169578969248168),
        (2.5, 1.566799236972411),
        (10.0, 2.993222846126381),
        (1234.5, 7.811568325302095),
        (260000000.0, 20.069339369539748),
        (270000000.0, 20.107079697522593),
        (1e300, 691.4686750787737),
    ];

    const ASINH: [(f64, f64); 12] = [
        (1e-09, 1e-09),
        (1e-05, 9.999999999833334e-06),
        (0.01, 0.009999833340832888),
        (0.3, 0.29567304756342244),
        (1.0, 0.881373587019543),
        (2.0, 1.4436354751788103),
        (2.5, 1.6472311463710958),
        (77.0, 5.03699476537355),
        (1000000.0, 14.50865773852447),
        (260000000.0, 20.069339369539748),
        (270000000.0, 20.107079697522593),
        (1e300, 691.4686750787737),
    ];

    const ATANH: [(f64, f64); 9] = [
        (1e-09, 1e-09),
        (1e-05, 1.0000000000333334e-05),
        (0.01, 0.010000333353334763),
        (0.25, 0.25541281188299536),
        (0.5, 0.5493061443340549),
        (0.75, 0.9729550745276566),
        (0.9, 1.4722194895832204),
        (0.999, 3.8002011672501994),
        (0.9999999, 8.40562139102231),
    ];
}
