// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.time.LocalDate
import java.time.LocalTime

/** The values of the fields of a page for dates and times. */
@RunWith(Parameterized::class)
class ParseDateAndTimeTest(private val value: String, private val date: LocalDate?, private val time: LocalTime?) {
    @Test
    fun `the value of a page is read`() = assertEquals(date to time, parseDateAndTime(value))

    companion object {
        private val newYear = LocalDate.of(2027, 1, 1)
        private val evening = LocalTime.of(23, 59)

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<Array<Any?>> = listOf(
            arrayOf("2027-01-01", newYear, null),
            arrayOf("23:59", null, evening),
            arrayOf("23:59:30", null, LocalTime.of(23, 59, 30)),
            arrayOf("2027-01-01T23:59", newYear, evening),
            arrayOf("2027-01", newYear, null),
            arrayOf("2028-02-29", LocalDate.of(2028, 2, 29), null),
            arrayOf("2027-02-29", null, null),
            arrayOf("2027-13-01", null, null),
            arrayOf("24:61", null, null),
            arrayOf("", null, null),
            arrayOf("T", null, null),
            arrayOf("text", null, null),
            arrayOf("2027-W01", null, null),
        )
    }
}

@RunWith(Parameterized::class)
class FormatDateTest(private val type: String, private val date: LocalDate, private val expected: String) {
    @Test
    fun `the page gets the value that it expects`() = assertEquals(expected, formatDate(date, type))

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0} of {1}")
        fun cases(): List<Array<Any>> = listOf(
            arrayOf("date", LocalDate.of(2027, 1, 1), "2027-01-01"),
            arrayOf("date", LocalDate.of(2027, 12, 31), "2027-12-31"),
            arrayOf("month", LocalDate.of(2027, 3, 15), "2027-03"),
            arrayOf("week", LocalDate.of(2027, 1, 4), "2027-W01"),
            // The first days of a year can be of the last week of the one before.
            arrayOf("week", LocalDate.of(2027, 1, 1), "2026-W53"),
            arrayOf("week", LocalDate.of(2024, 12, 31), "2025-W01"),
        )
    }
}
