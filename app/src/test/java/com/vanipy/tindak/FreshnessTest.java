package com.vanipy.tindak;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/**
 * Freshness decides whether a synced list replaces the one on the phone. It
 * compares parsed instants, not strings, so "2026-11-12T07:01:00Z" and
 * "2026-11-12T14:01:00+07:00" are the same generation. A feed with no
 * generation, or one this phone cannot parse, is UNKNOWN: the sync then
 * proceeds as it always did rather than inventing an order.
 */
public class FreshnessTest {
    @Test
    public void newerSameAndOlderAreComparedOnInstants() {
        assertEquals(Freshness.Result.NEWER,
                Freshness.compare("2026-11-12T07:02:00Z", "2026-11-12T07:01:00Z"));
        assertEquals(Freshness.Result.SAME,
                Freshness.compare("2026-11-12T14:01:00+07:00", "2026-11-12T07:01:00Z"));
        assertEquals(Freshness.Result.OLDER,
                Freshness.compare("2026-11-12T07:00:00Z", "2026-11-12T07:01:00Z"));
    }

    @Test
    public void anAbsentGenerationIsUnknownNotNewer() {
        assertEquals(Freshness.Result.UNKNOWN, Freshness.compare(null, "2026-11-12T07:01:00Z"));
        assertEquals(Freshness.Result.UNKNOWN, Freshness.compare("", "2026-11-12T07:01:00Z"));
    }

    @Test
    public void nothingHeldOnThePhoneMeansTheFeedIsNewer() {
        assertEquals(Freshness.Result.NEWER, Freshness.compare("2026-11-12T07:01:00Z", null));
        assertEquals(Freshness.Result.NEWER, Freshness.compare("2026-11-12T07:01:00Z", ""));
    }

    @Test
    public void anUnparsableGenerationIsUnknown() {
        assertEquals(Freshness.Result.UNKNOWN, Freshness.compare("not a date", "2026-11-12T07:01:00Z"));
        assertEquals(Freshness.Result.UNKNOWN, Freshness.compare("2026-11-12T07:01:00Z", "12 Nov 2026"));
    }

    @Test
    public void epochParsingUsesTheOffsetInTheString() throws Exception {
        assertEquals(1794466860L, Freshness.parseEpoch("2026-11-12T07:01:00Z"));
        assertEquals(Freshness.parseEpoch("2026-11-12T07:01:00Z"),
                Freshness.parseEpoch("2026-11-12T14:01:00+07:00"));
    }

    @Test
    public void everyResultIsReachable() {
        // The enum is the sync's four-way answer; a missing constant would
        // silently fold one case into another.
        assertEquals(4, Freshness.Result.values().length);
        assertEquals(Freshness.Result.OLDER, Freshness.Result.valueOf("OLDER"));
    }
}
