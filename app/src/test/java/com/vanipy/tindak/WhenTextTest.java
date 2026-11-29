package com.vanipy.tindak;

import static org.junit.Assert.assertEquals;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** The "when" feed field: every dated row shows its date line, parsed defensively. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 32)
public class WhenTextTest {
    @Test public void dateOnlyShowsWeekdayAndDate() {
        assertEquals("Mon Jan 12", WhenText.format("2026-01-12"));
    }

    @Test public void dateTimeShowsDateAndTime() {
        assertEquals("Mon Jan 12, 09:00", WhenText.format("2026-01-12T09:00:00+07:00"));
        assertEquals("Mon Jan 12, 09:00", WhenText.format("2026-01-12T09:00:00Z"));
    }

    @Test public void absentOrBrokenShowsNothing() {
        assertEquals("", WhenText.format(null));
        assertEquals("", WhenText.format(""));
        assertEquals("", WhenText.format("   "));
        assertEquals("", WhenText.format("soonish"));
        assertEquals("", WhenText.format("2026-13-99"));
    }

    @Test public void parserCarriesWhenThrough() throws Exception {
        String json = "{\"sections\":[{\"id\":\"s\",\"title\":\"Upcoming\",\"items\":["
                + "{\"id\":\"a\",\"title\":\"x\",\"when\":\"2026-01-12\"},"
                + "{\"id\":\"b\",\"title\":\"y\"}]}]}";
        FeedParser.Feed feed = FeedParser.parse(json);
        assertEquals("2026-01-12", feed.sections.get(0).items.get(0).when);
        assertEquals("Mon Jan 12", WhenText.format(feed.sections.get(0).items.get(0).when));
        assertEquals("", feed.sections.get(0).items.get(1).when);
    }
}
