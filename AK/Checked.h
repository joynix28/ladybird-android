/*
 * Copyright (c) 2020-2021, Andreas Kling <andreas@ladybird.org>
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

#pragma once

#include <AK/Assertions.h>
#include <AK/Concepts.h>
#include <AK/NumericLimits.h>
#include <AK/StdLibExtras.h>

namespace AK {

// Whether a value is one of Destination too, so that a cast to it changes nothing.
// NB: Of an integer and a floating-point type, this only tells whether it is in range. The cast may still round it.
template<typename Destination, typename Source>
[[nodiscard]] constexpr bool is_within_range(Source value)
{
    using From = NumericLimits<Source>;
    using To = NumericLimits<Destination>;

    if constexpr (FloatingPoint<Destination> && (!FloatingPoint<Source> || To::digits() >= From::digits())) {
        return true;
    } else if constexpr (FloatingPoint<Source>) {
        // Source may not have the largest value of Destination, but it has the power of two right after it.
        auto limit = static_cast<Source>(1);
        for (size_t i = 0; i < To::digits(); ++i)
            limit *= 2;
        auto lower_limit = To::is_signed() ? -limit : static_cast<Source>(0);
        // NB: The cast is undefined for a value out of range. No comparison with a NaN is true, so it is in no range.
        return value >= lower_limit && value < limit && static_cast<Source>(static_cast<Destination>(value)) == value;
    } else if constexpr (From::is_signed() && To::is_signed()) {
        return value >= To::min() && value <= To::max();
    } else if constexpr (From::is_signed()) {
        return value >= 0 && static_cast<MakeUnsigned<Source>>(value) <= To::max();
    } else if constexpr (To::is_signed()) {
        return value <= static_cast<MakeUnsigned<Destination>>(To::max());
    } else {
        return value <= To::max();
    }
}

// An integer that remembers whether anything done to it overflowed. Its value cannot be read from then on.
template<Integral T>
class Checked {
public:
    constexpr Checked() = default;

    explicit constexpr Checked(T value)
        : m_value(value)
    {
    }

    template<Integral U>
    constexpr Checked(U value)
        : m_value(static_cast<T>(value))
        , m_overflow(!is_within_range<T>(value))
    {
    }

    constexpr Checked(Checked const&) = default;
    constexpr Checked& operator=(Checked const&) = default;

    // NB: A zero is left behind where an integer was moved from.
    constexpr Checked(Checked&& other)
        : m_value(exchange(other.m_value, static_cast<T>(0)))
        , m_overflow(exchange(other.m_overflow, false))
    {
    }

    constexpr Checked& operator=(Checked&& other)
    {
        Checked const moved { move(other) };
        return *this = moved;
    }

    template<typename U>
    constexpr Checked& operator=(U value)
    {
        return *this = Checked(value);
    }

    [[nodiscard]] constexpr bool has_overflow() const { return m_overflow; }

    ALWAYS_INLINE constexpr T value() const
    {
        VERIFY(!m_overflow);
        return m_value;
    }

    // What a plain integer would hold.
    ALWAYS_INLINE constexpr T value_unchecked() const { return m_value; }

    ALWAYS_INLINE constexpr bool operator!() const { return value() == 0; }

    constexpr void add(T other) { m_overflow |= __builtin_add_overflow(m_value, other, &m_value); }
    constexpr void sub(T other) { m_overflow |= __builtin_sub_overflow(m_value, other, &m_value); }
    constexpr void mul(T other) { m_overflow |= __builtin_mul_overflow(m_value, other, &m_value); }

    constexpr void div(T other)
    {
        if (can_divide_by(other))
            m_value /= other;
        else
            m_overflow = true;
    }

    constexpr void mod(T other)
    {
        if (can_divide_by(other))
            m_value %= other;
        else
            m_overflow = true;
    }

#define __ENUMERATE_CHECKED_ASSIGNMENT(op, function)     \
    constexpr Checked& operator op(T other)              \
    {                                                    \
        function(other);                                 \
        return *this;                                    \
    }                                                    \
    constexpr Checked& operator op(Checked const& other) \
    {                                                    \
        m_overflow |= other.m_overflow;                  \
        function(other.m_value);                         \
        return *this;                                    \
    }

    __ENUMERATE_CHECKED_ASSIGNMENT(+=, add)
    __ENUMERATE_CHECKED_ASSIGNMENT(-=, sub)
    __ENUMERATE_CHECKED_ASSIGNMENT(*=, mul)
    __ENUMERATE_CHECKED_ASSIGNMENT(/=, div)
    __ENUMERATE_CHECKED_ASSIGNMENT(%=, mod)
#undef __ENUMERATE_CHECKED_ASSIGNMENT

    constexpr Checked& operator++()
    {
        add(1);
        return *this;
    }

    constexpr Checked& operator--()
    {
        sub(1);
        return *this;
    }

    constexpr Checked operator++(int)
    {
        Checked previous { *this };
        ++*this;
        return previous;
    }

    constexpr Checked operator--(int)
    {
        Checked previous { *this };
        --*this;
        return previous;
    }

    template<typename U, typename V>
    [[nodiscard]] static constexpr bool addition_would_overflow(U u, V v)
    {
        T sum {};
        return __builtin_add_overflow(u, v, &sum);
    }

    template<typename... Ts>
    [[nodiscard]] static constexpr bool addition_would_overflow(Ts... values)
    requires(sizeof...(Ts) > 2)
    {
        Checked sum;
        ((sum += values), ...);
        return sum.has_overflow();
    }

    template<typename U, typename V>
    [[nodiscard]] static constexpr bool multiplication_would_overflow(U u, V v)
    {
        T product {};
        return __builtin_mul_overflow(u, v, &product);
    }

private:
    // Nothing can be divided by zero, and the smallest integer divided by -1 would be larger than the largest one.
    constexpr bool can_divide_by(T divisor) const
    {
        if constexpr (IsSigned<T>) {
            if (divisor == static_cast<T>(-1) && m_value == NumericLimits<T>::min())
                return false;
        }
        return divisor != 0;
    }

    T m_value {};
    bool m_overflow { false };
};

#define __ENUMERATE_CHECKED_ARITHMETIC(op, assignment)                                \
    template<typename T>                                                              \
    constexpr Checked<T> operator op(Checked<T> const& left, Checked<T> const& right) \
    {                                                                                 \
        Checked<T> result { left };                                                   \
        result assignment right;                                                      \
        return result;                                                                \
    }

__ENUMERATE_CHECKED_ARITHMETIC(+, +=)
__ENUMERATE_CHECKED_ARITHMETIC(-, -=)
__ENUMERATE_CHECKED_ARITHMETIC(*, *=)
__ENUMERATE_CHECKED_ARITHMETIC(/, /=)
__ENUMERATE_CHECKED_ARITHMETIC(%, %=)
#undef __ENUMERATE_CHECKED_ARITHMETIC

#define __ENUMERATE_CHECKED_COMPARISON(op)                      \
    template<typename T>                                        \
    constexpr bool operator op(Checked<T> const& left, T right) \
    {                                                           \
        return left.value() op right;                           \
    }                                                           \
    template<typename T>                                        \
    constexpr bool operator op(T left, Checked<T> const& right) \
    {                                                           \
        return left op right.value();                           \
    }

__ENUMERATE_CHECKED_COMPARISON(==)
__ENUMERATE_CHECKED_COMPARISON(!=)
__ENUMERATE_CHECKED_COMPARISON(<)
__ENUMERATE_CHECKED_COMPARISON(<=)
__ENUMERATE_CHECKED_COMPARISON(>)
__ENUMERATE_CHECKED_COMPARISON(>=)
#undef __ENUMERATE_CHECKED_COMPARISON

template<typename T>
constexpr Checked<T> make_checked(T value)
{
    return Checked<T>(value);
}

}

#if USING_AK_GLOBALLY
using AK::Checked;
using AK::make_checked;
#endif
