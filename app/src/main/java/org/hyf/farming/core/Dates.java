package org.hyf.farming.core;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

public final class Dates {
    private Dates() {}

    public static final DateTimeFormatter ISO = DateTimeFormatter.ISO_LOCAL_DATE;
    public static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.US);
    public static final DateTimeFormatter NICE = DateTimeFormatter.ofPattern("MMM dd, yyyy", Locale.US);
    public static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("MMM dd", Locale.US);

    public static String today() { return LocalDate.now().format(ISO); }
    public static String now() { return LocalDateTime.now().format(TS); }
    public static String plusDays(int d) { return LocalDate.now().plusDays(d).format(ISO); }

    public static LocalDate parse(String iso) {
        try {
            return LocalDate.parse(iso.length() > 10 ? iso.substring(0, 10) : iso, ISO);
        } catch (Exception e) {
            return null;
        }
    }

    public static String nice(String iso) {
        LocalDate d = parse(iso);
        return d == null ? (iso == null ? "-" : iso) : d.format(NICE);
    }

    public static String shortDate(String iso) {
        LocalDate d = parse(iso);
        return d == null ? (iso == null ? "-" : iso) : d.format(SHORT);
    }

    /** Days from a to today; negative if a is in the future. */
    public static long daysSince(String iso) {
        LocalDate d = parse(iso);
        return d == null ? 0 : ChronoUnit.DAYS.between(d, LocalDate.now());
    }

    public static String season(LocalDate d) {
        int m = d.getMonthValue();
        String s = m >= 3 && m <= 5 ? "Spring" : m >= 6 && m <= 8 ? "Summer" : m >= 9 && m <= 11 ? "Autumn" : "Winter";
        return d.getYear() + " (" + s + ")";
    }
}
