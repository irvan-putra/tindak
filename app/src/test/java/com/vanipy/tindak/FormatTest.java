package com.vanipy.tindak;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/**
 * The byte line under the sync progress bar. A download with no declared
 * length must read as a byte count, never as a made-up percentage.
 */
public class FormatTest {
    @Test
    public void unknownLengthIsAQuestionMark() {
        assertEquals("?", Format.mb(-1));
    }

    @Test
    public void underAMegabyteIsWholeKilobytes() {
        assertEquals("0 KB", Format.mb(0));
        assertEquals("0 KB", Format.mb(1023));
        assertEquals("1 KB", Format.mb(1024));
        assertEquals("1023 KB", Format.mb(1024 * 1024 - 1));
    }

    @Test
    public void aMegabyteAndUpIsOneDecimal() {
        assertEquals("1.0 MB", Format.mb(1024 * 1024));
        assertEquals("5.0 MB", Format.mb(5L * 1024 * 1024));
        assertEquals("1.5 MB", Format.mb(1024 * 1024 + 512 * 1024));
    }
}
