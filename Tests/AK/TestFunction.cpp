/*
 * Copyright (c) 2026, Gregory Bertilson <gregory@ladybird.org>
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

#include <LibTest/TestCase.h>

#include <AK/Array.h>
#include <AK/Function.h>
#include <AK/NonnullRefPtr.h>
#include <AK/RefCounted.h>
#include <AK/Vector.h>

namespace {

struct CopyOnly {
    int& instance_count;

    CopyOnly(int& count)
        : instance_count(count)
    {
        instance_count++;
    }

    CopyOnly(CopyOnly const& other)
        : instance_count(other.instance_count)
    {
        instance_count++;
    }

    ~CopyOnly()
    {
        instance_count--;
    }
};

}

TEST_CASE(move_construction_destroys_old_inline_wrapper)
{
    int instance_count = 0;

    {
        Function<void()> source = [captured = CopyOnly(instance_count)]() {
            (void)captured;
        };
        EXPECT_EQ(instance_count, 1);

        Function<void()> destination = move(source);
        EXPECT_EQ(instance_count, 1);

        source = nullptr;
        EXPECT_EQ(instance_count, 1);
    }

    EXPECT_EQ(instance_count, 0);
}

TEST_CASE(move_assignment_destroys_old_inline_wrapper)
{
    int instance_count = 0;

    {
        Function<void()> source = [captured = CopyOnly(instance_count)]() {
            (void)captured;
        };
        EXPECT_EQ(instance_count, 1);

        Function<void()> destination;
        destination = move(source);
        EXPECT_EQ(instance_count, 1);

        source = nullptr;
        EXPECT_EQ(instance_count, 1);
    }

    EXPECT_EQ(instance_count, 0);
}

TEST_CASE(outline_wrapper_respects_callable_alignment)
{
    struct alignas(64) OverAligned {
        int value { 42 };
    };

    Function<bool()> function = [captured = OverAligned {}]() {
        return bit_cast<FlatPtr>(&captured) % alignof(OverAligned) == 0 && captured.value == 42;
    };
    EXPECT(function());

    Function<bool()> moved = move(function);
    EXPECT(moved());
}

TEST_CASE(callable_that_clears_its_function_stays_until_it_returns)
{
    int instance_count = 0;
    int instance_count_after_clearing = 0;

    Function<void()> function;
    function = [&, captured = CopyOnly(instance_count)]() {
        function = nullptr;
        instance_count_after_clearing = instance_count;
    };
    function();

    EXPECT_EQ(instance_count_after_clearing, 1);
    EXPECT_EQ(instance_count, 0);
    EXPECT(!function);
}

TEST_CASE(large_callable_moves_with_its_function)
{
    int instance_count = 0;

    {
        Function<int()> source = [captured = CopyOnly(instance_count), padding = Array<u64, 16> {}]() {
            return static_cast<int>(padding.size());
        };
        EXPECT_EQ(instance_count, 1);

        auto destination = move(source);
        EXPECT(!source);
        EXPECT_EQ(instance_count, 1);
        EXPECT_EQ(destination(), 16);
    }

    EXPECT_EQ(instance_count, 0);
}

TEST_CASE(function_pointer)
{
    Function<int(int)> function = +[](int value) { return 2 * value; };
    EXPECT_EQ(function(21), 42);

    int (*no_function)(int) = nullptr;
    function = no_function;
    EXPECT(!function);
}
