/*
 * Copyright (c) 2022, Sam Atkins <atkinssj@serenityos.org>
 * Copyright (c) 2023, Aliaksandr Kalenik <kalenik.aliaksandr@gmail.com>
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

#pragma once

#include <AK/Concepts.h>
#include <AK/Debug.h>
#include <AK/DistinctNumeric.h>
#include <AK/Math.h>
#include <AK/SaturatingMath.h>
#include <AK/Traits.h>
#include <LibGfx/Forward.h>
#include <LibGfx/Rect.h>
#include <LibIPC/Forward.h>
#include <LibWebCommon/Export.h>
#include <math.h>

namespace Web {

/// DevicePixels: A position or length on the physical display.
AK_TYPEDEF_DISTINCT_NUMERIC_GENERAL(int, DevicePixels, Arithmetic, CastToUnderlying, Comparison, Increment);

template<Integral T>
constexpr bool operator==(DevicePixels left, T right) { return left.value() == right; }

template<Integral T>
constexpr bool operator!=(DevicePixels left, T right) { return left.value() != right; }

template<Integral T>
constexpr bool operator>(DevicePixels left, T right) { return left.value() > right; }

template<Integral T>
constexpr bool operator<(DevicePixels left, T right) { return left.value() < right; }

template<Integral T>
constexpr bool operator>=(DevicePixels left, T right) { return left.value() >= right; }

template<Integral T>
constexpr bool operator<=(DevicePixels left, T right) { return left.value() <= right; }

template<Integral T>
constexpr DevicePixels operator*(DevicePixels left, T right) { return left.value() * right; }
template<Integral T>
constexpr DevicePixels operator*(T left, DevicePixels right) { return right * left; }

template<Integral T>
constexpr DevicePixels operator/(DevicePixels left, T right) { return left.value() / right; }

template<Integral T>
constexpr DevicePixels operator%(DevicePixels left, T right) { return left.value() % right; }

class CSSPixelFraction;

/// CSSPixels: A position or length in CSS "reference pixels", independent of zoom or screen DPI.
/// See https://www.w3.org/TR/css-values-3/#reference-pixel
///
/// It counts in 64ths of a pixel, so that the sums of a layout are exact where those of floating-point numbers are not.
/// A length that is out of range becomes the closest one in range, and never wraps around.
class WEBCOMMON_API CSSPixels {
public:
    static constexpr i32 fractional_bits = 6;
    static constexpr i32 fixed_point_denominator = 1 << fractional_bits;
    // The bits of the raw value that are after the point.
    static constexpr i32 radix_mask = fixed_point_denominator - 1;

    static constexpr i32 max_integer_value = NumericLimits<i32>::max() >> fractional_bits;
    static constexpr i32 min_integer_value = NumericLimits<i32>::min() >> fractional_bits;

    constexpr CSSPixels() = default;

    template<Signed I>
    constexpr CSSPixels(I value)
    {
        if (value < min_integer_value) [[unlikely]]
            m_value = NumericLimits<i32>::min();
        else if (value > max_integer_value) [[unlikely]]
            m_value = NumericLimits<i32>::max();
        else
            m_value = static_cast<i32>(value) * fixed_point_denominator;
    }

    template<Unsigned U>
    constexpr CSSPixels(U value)
        : m_value(value > max_integer_value ? NumericLimits<i32>::max() : static_cast<i32>(value) * fixed_point_denominator)
    {
    }

    template<FloatingPoint F>
    explicit CSSPixels(F value)
        : CSSPixels(nearest_value_for(value))
    {
    }

    template<FloatingPoint F>
    static CSSPixels nearest_value_for(F value)
    {
        return from_64ths(value, [](F count) { return count; });
    }

    template<FloatingPoint F>
    static CSSPixels floored_value_for(F value)
    {
        return from_64ths(value, [](F count) { return static_cast<F>(floor(count)); });
    }

    template<FloatingPoint F>
    static CSSPixels truncated_value_for(F value)
    {
        return from_64ths(value, [](F count) { return static_cast<F>(trunc(count)); });
    }

    static constexpr CSSPixels from_raw(int value)
    {
        CSSPixels pixels;
        pixels.m_value = value;
        return pixels;
    }

    static constexpr CSSPixels min() { return from_raw(NumericLimits<i32>::min()); }
    static constexpr CSSPixels max() { return from_raw(NumericLimits<i32>::max()); }
    static constexpr CSSPixels smallest_positive_value() { return from_raw(1); }

    constexpr int raw_value() const { return m_value; }
    constexpr void set_raw_value(int value) { m_value = value; }

    constexpr double to_double() const { return static_cast<double>(m_value) / fixed_point_denominator; }
    constexpr float to_float() const { return static_cast<float>(m_value) / fixed_point_denominator; }
    constexpr int to_int() const { return m_value / fixed_point_denominator; }

    explicit operator double() const { return to_double(); }
    explicit operator float() const { return to_float(); }
    explicit operator int() const { return to_int(); }

    // Whether this may stand for a length that is out of range.
    constexpr bool might_be_saturated() const { return *this == min() || *this == max(); }

    constexpr bool operator==(CSSPixels const& other) const = default;

    constexpr int operator<=>(CSSPixels const& other) const
    {
        return (m_value > other.m_value) - (m_value < other.m_value);
    }

    constexpr CSSPixels operator+() const { return *this; }
    constexpr CSSPixels operator-() const { return CSSPixels {} - *this; }
    constexpr CSSPixels abs() const { return m_value < 0 ? -*this : *this; }

    constexpr CSSPixels operator+(CSSPixels const& other) const { return from_raw(saturating_add(m_value, other.m_value)); }
    constexpr CSSPixels operator-(CSSPixels const& other) const { return from_raw(saturating_sub(m_value, other.m_value)); }

    // Rounds to the nearest 64th, and to the even one of two that are as near.
    constexpr CSSPixels operator*(CSSPixels const& other) const
    {
        // This counts in 64ths of a 64th.
        auto product = static_cast<i64>(m_value) * other.m_value;
        auto floored = AK::clamp_to<int>(product >> fractional_bits);
        auto remainder = product & radix_mask;

        constexpr auto half = fixed_point_denominator / 2;
        bool rounds_up = remainder > half || (remainder == half && (floored & 1) != 0);
        return from_raw(saturating_add(floored, rounds_up ? 1 : 0));
    }

    constexpr CSSPixels operator*(CSSPixelFraction const& other) const;
    constexpr CSSPixelFraction operator/(CSSPixels const& other) const;
    constexpr CSSPixels operator/(CSSPixelFraction const& other) const;

    constexpr CSSPixels& operator++() { return *this += from_raw(fixed_point_denominator); }
    constexpr CSSPixels& operator--() { return *this -= from_raw(fixed_point_denominator); }

    constexpr CSSPixels& operator+=(CSSPixels const& other) { return *this = *this + other; }
    constexpr CSSPixels& operator-=(CSSPixels const& other) { return *this = *this - other; }
    constexpr CSSPixels& operator*=(CSSPixels const& other) { return *this = *this * other; }
    constexpr CSSPixels& operator*=(CSSPixelFraction const& other) { return *this = *this * other; }

    CSSPixels scaled(float factor) const { return CSSPixels(to_float() * factor); }
    CSSPixels scaled(double factor) const { return CSSPixels(to_double() * factor); }

    CSSPixels& scale_by(float factor) { return *this = scaled(factor); }
    CSSPixels& scale_by(double factor) { return *this = scaled(factor); }

private:
    template<FloatingPoint F>
    static CSSPixels from_64ths(F value, auto round)
    {
        if (isnan(value))
            return {};

        auto pixels = from_raw(AK::clamp_to<int>(round(value * fixed_point_denominator)));

        if constexpr (LIBWEB_CSS_DEBUG) {
            // NB: A factor that is smaller than a 64th is lost, and whatever is scaled back up by it is wrong by a lot.
            if (pixels.m_value == 0 && value != 0)
                dbgln("CSSPixels: {} is too small to be a length other than zero", value);
        }

        return pixels;
    }

    i32 m_value { 0 };
};

template<Integral T>
constexpr bool operator==(CSSPixels left, T right) { return left == CSSPixels(right); }
inline bool operator==(CSSPixels left, float right) { return left.to_float() == right; }
inline bool operator==(CSSPixels left, double right) { return left.to_double() == right; }

template<Integral T>
constexpr bool operator>(CSSPixels left, T right) { return left > CSSPixels(right); }
inline bool operator>(CSSPixels left, float right) { return left.to_float() > right; }
inline bool operator>(CSSPixels left, double right) { return left.to_double() > right; }

template<Integral T>
constexpr bool operator<(CSSPixels left, T right) { return left < CSSPixels(right); }
inline bool operator<(CSSPixels left, float right) { return left.to_float() < right; }
inline bool operator<(CSSPixels left, double right) { return left.to_double() < right; }

template<Integral T>
constexpr CSSPixels operator*(CSSPixels left, T right) { return left * CSSPixels(right); }
inline float operator*(CSSPixels left, float right) { return left.to_float() * right; }
inline double operator*(CSSPixels left, double right) { return left.to_double() * right; }

template<Integral T>
constexpr CSSPixels operator*(T left, CSSPixels right) { return CSSPixels(left) * right; }
inline float operator*(float left, CSSPixels right) { return right.to_float() * left; }
inline double operator*(double left, CSSPixels right) { return right.to_double() * left; }

class CSSPixelFraction {
public:
    constexpr CSSPixelFraction(CSSPixels numerator, CSSPixels denominator)
        : m_numerator(numerator)
        , m_denominator(denominator)
    {
        VERIFY(denominator != 0);
    }

    explicit constexpr CSSPixelFraction(CSSPixels value)
        : m_numerator(value)
        , m_denominator(1)
    {
    }

    template<Signed I>
    constexpr CSSPixelFraction(I numerator, I denominator = 1)
        : m_numerator(numerator)
        , m_denominator(denominator)
    {
        VERIFY(denominator != 0);
    }

    template<FloatingPoint F>
    constexpr CSSPixelFraction(F numerator, F denominator = 1)
    {
        if (CSSPixels::nearest_value_for(denominator) == 0) {
            numerator = numerator / denominator;
            denominator = 1;
        }

        m_numerator = CSSPixels(numerator);
        m_denominator = CSSPixels(denominator);

        VERIFY(denominator != 0);
    }

    constexpr operator CSSPixels() const
    {
        i64 wide_value = m_numerator.raw_value();
        wide_value <<= CSSPixels::fractional_bits;
        wide_value /= m_denominator.raw_value();
        return CSSPixels::from_raw(AK::clamp_to<int>(wide_value));
    }

    constexpr CSSPixels operator-(CSSPixels const& other) const
    {
        return CSSPixels(*this) - other;
    }
    constexpr CSSPixels operator+(CSSPixels const& other) const
    {
        return CSSPixels(*this) + other;
    }

    constexpr CSSPixelFraction operator-() const
    {
        return CSSPixelFraction(-numerator(), denominator());
    }

    constexpr int operator<=>(CSSPixelFraction const& other) const
    {
        auto left = static_cast<i64>(m_numerator.raw_value()) * other.m_denominator.raw_value();
        auto right = static_cast<i64>(other.m_numerator.raw_value()) * m_denominator.raw_value();
        if (left > right)
            return 1;
        if (left < right)
            return -1;
        return 0;
    }

    template<Signed I>
    constexpr int operator<=>(I const& other) const
    {
        return *this <=> CSSPixelFraction(other);
    }

    constexpr CSSPixels numerator() const { return m_numerator; }
    constexpr CSSPixels denominator() const { return m_denominator; }

    float to_float() const { return m_numerator.to_float() / m_denominator.to_float(); }
    double to_double() const { return m_numerator.to_double() / m_denominator.to_double(); }
    int to_int() const { return CSSPixels(*this).to_int(); }
    bool might_be_saturated() const { return CSSPixels(*this).might_be_saturated(); }

private:
    CSSPixels m_numerator;
    CSSPixels m_denominator;
};

constexpr CSSPixels CSSPixels::operator*(CSSPixelFraction const& other) const
{
    i64 wide_value = raw_value();
    wide_value *= other.numerator().raw_value();
    wide_value /= other.denominator().raw_value();
    return CSSPixels::from_raw(AK::clamp_to<int>(wide_value));
}

constexpr CSSPixelFraction CSSPixels::operator/(CSSPixels const& other) const
{
    return CSSPixelFraction(*this, other);
}
constexpr CSSPixels CSSPixels::operator/(CSSPixelFraction const& other) const
{
    i64 wide_value = raw_value();
    wide_value *= other.denominator().raw_value();
    wide_value /= other.numerator().raw_value();
    return CSSPixels::from_raw(AK::clamp_to<int>(wide_value));
}

template<Integral T>
constexpr CSSPixelFraction operator/(CSSPixels left, T right) { return left / CSSPixels(right); }
inline float operator/(CSSPixels left, float right) { return left.to_float() / right; }
inline double operator/(CSSPixels left, double right) { return left.to_double() / right; }

using CSSPixelPoint = Gfx::Point<CSSPixels>;
using CSSPixelRect = Gfx::Rect<CSSPixels>;
using CSSPixelSize = Gfx::Size<CSSPixels>;

using DevicePixelPoint = Gfx::Point<DevicePixels>;
using DevicePixelRect = Gfx::Rect<DevicePixels>;
using DevicePixelSize = Gfx::Size<DevicePixels>;

}

constexpr Web::CSSPixels abs(Web::CSSPixels const& value)
{
    return value.abs();
}

constexpr Web::CSSPixels floor(Web::CSSPixels const& value)
{
    return Web::CSSPixels::from_raw(value.raw_value() & ~Web::CSSPixels::radix_mask);
}

constexpr Web::CSSPixels ceil(Web::CSSPixels const& value)
{
    auto floor_value = value.raw_value() & ~Web::CSSPixels::radix_mask;
    auto ceil_value = floor_value + (value.raw_value() & Web::CSSPixels::radix_mask ? Web::CSSPixels::fixed_point_denominator : 0);
    return Web::CSSPixels::from_raw(ceil_value);
}

constexpr Web::CSSPixels round(Web::CSSPixels const& value)
{
    // FIXME: Maybe do this with bit-fiddling instead
    if (value > 0)
        return floor(value + Web::CSSPixels::from_raw(Web::CSSPixels::fixed_point_denominator >> 1 /* 0.5 */));
    return ceil(value - Web::CSSPixels::from_raw(Web::CSSPixels::fixed_point_denominator >> 1 /* 0.5 */));
}

inline Web::CSSPixels sqrt(Web::CSSPixels const& value)
{
    return Web::CSSPixels::nearest_value_for(AK::sqrt(value.to_float()));
}

constexpr Web::DevicePixels abs(Web::DevicePixels const& value)
{
    return AK::abs(value.value());
}

template<>
template<>
[[nodiscard]] ALWAYS_INLINE Web::CSSPixelRect Web::CSSPixelRect::to_rounded<Web::CSSPixels>() const
{
    return {
        round(x()),
        round(y()),
        round(width()),
        round(height()),
    };
}

namespace AK {

template<>
struct Traits<Web::CSSPixels> : public DefaultTraits<Web::CSSPixels> {
    static unsigned hash(Web::CSSPixels const& key)
    {
        return Traits<int>::hash(key.raw_value());
    }

    static bool equals(Web::CSSPixels const& a, Web::CSSPixels const& b)
    {
        return a == b;
    }
};

template<>
struct Traits<Web::DevicePixels> : public DefaultTraits<Web::DevicePixels> {
    static unsigned hash(Web::DevicePixels const& key)
    {
        return Traits<Web::DevicePixels::Type>::hash(key.value());
    }

    static bool equals(Web::DevicePixels const& a, Web::DevicePixels const& b)
    {
        return a == b;
    }
};

template<>
struct Formatter<Web::CSSPixels> : Formatter<double> {
    ErrorOr<void> format(FormatBuilder& builder, Web::CSSPixels const& value)
    {
        return Formatter<double>::format(builder, value.to_double());
    }
};

template<>
struct Formatter<Web::DevicePixels> : Formatter<Web::DevicePixels::Type> {
    ErrorOr<void> format(FormatBuilder& builder, Web::DevicePixels const& value)
    {
        return Formatter<Web::DevicePixels::Type>::format(builder, value.value());
    }
};

}

namespace IPC {

template<>
WEBCOMMON_API ErrorOr<void> encode(Encoder& encoder, Web::CSSPixelPoint const& value);
template<>
WEBCOMMON_API ErrorOr<Web::CSSPixelPoint> decode(Decoder& decoder);

}

#include <LibWebCommon/PixelUnitsCodecs.h>
