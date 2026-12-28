package com.taskorbit.common;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

public final class IstTime {
    public static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    public static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd MMM yyyy");
    public static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a");

    private IstTime() {}

    public static ZonedDateTime now() {
        return ZonedDateTime.now(IST);
    }

    public static LocalDate today() {
        return LocalDate.now(IST);
    }

    public static String currentFinancialYear() {
        return financialYearFor(today());
    }

    public static String financialYearFor(LocalDate date) {
        int year = date.getYear();
        int month = date.getMonthValue();
        int startYear = (month >= 4) ? year : year - 1;
        int endYearShort = (startYear + 1) % 100;
        return String.format("%d-%02d", startYear, endYearShort);
    }

    public static String formatInstant(Instant instant) {
        if (instant == null) return "";
        return instant.atZone(IST).format(DATE_TIME_FMT) + " IST";
    }
}
