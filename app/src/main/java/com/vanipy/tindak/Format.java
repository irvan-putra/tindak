package com.vanipy.tindak;

import java.util.Locale;

/** Small shared display formatters. */
public final class Format {
    private Format() { }

    /** Bytes for progress lines: KB under a megabyte, one-decimal MB above. */
    public static String mb(long bytes) {
        if (bytes < 0) return "?";
        if (bytes < 1024 * 1024) return (bytes / 1024) + " KB";
        return String.format(Locale.US, "%.1f MB", bytes / 1048576.0);
    }
}
