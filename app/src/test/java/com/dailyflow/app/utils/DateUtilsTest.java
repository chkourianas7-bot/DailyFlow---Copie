package com.dailyflow.app.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.time.LocalDate;

public class DateUtilsTest {

    @Test
    public void isoRoundTripKeepsTheCalendarDay() {
        LocalDate date = LocalDate.of(2026, 12, 31);
        String iso = DateUtils.toIso(date);

        assertEquals("2026-12-31", iso);
        assertEquals(date, DateUtils.parseDate(iso));
    }

    @Test
    public void invalidDatesReturnNullInsteadOfThrowing() {
        assertNull(DateUtils.parseDate(null));
        assertNull(DateUtils.parseDate(""));
        assertNull(DateUtils.parseDate("31-12-2026"));
        assertNull(DateUtils.parseDate("2026-02-30"));
    }

    @Test
    public void weekStartsOnMondayAndContainsSevenDays() {
        LocalDate wednesday = LocalDate.of(2026, 5, 20);
        LocalDate monday = DateUtils.startOfWeek(wednesday);

        assertEquals(LocalDate.of(2026, 5, 18), monday);
        assertEquals(7, DateUtils.weekDays(monday).size());
        assertEquals(LocalDate.of(2026, 5, 24),
                DateUtils.weekDays(monday).get(6));
    }

    @Test
    public void monthDaysMatchMonthLength() {
        assertEquals(29, DateUtils.monthDays(java.time.YearMonth.of(2028, 2)).size());
        assertEquals(31, DateUtils.monthDays(java.time.YearMonth.of(2026, 7)).size());
    }

    @Test
    public void timeParsingAcceptsOnly24HourStorageFormat() {
        assertEquals(java.time.LocalTime.of(7, 5), DateUtils.parseTime("07:05"));
        assertNull(DateUtils.parseTime("7:05"));
        assertNull(DateUtils.parseTime("25:00"));
    }
}
