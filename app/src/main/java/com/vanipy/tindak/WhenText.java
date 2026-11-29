package com.vanipy.tindak;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Formats the optional "when" feed field into the row's date line, so every
 * dated row can show its date (and time where there is one). The app never
 * invents a date: an absent or unparsable value shows nothing.
 */
public final class WhenText {
    private WhenText() { }

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEE MMM d", Locale.US);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.US);

    /**
     * Display text for an ISO date ("2026-01-12") or an ISO datetime with
     * offset ("2026-01-12T09:00:00+07:00"); "" when absent or unparsable.
     */
    public static String format(String when) {
        if (when == null) return "";
        String w = when.trim();
        if (w.isEmpty()) return "";
        try {
            if (w.length() == 10) return LocalDate.parse(w).format(DATE);
            OffsetDateTime odt = OffsetDateTime.parse(w);
            return odt.format(DATE) + ", " + odt.format(TIME);
        } catch (Exception e) {
            return "";
        }
    }
}
