package com.vanipy.tindak;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 32)
public class FeedViewTest {
    private static final String JSON = "{\"generated_at\":\"x\",\"sections\":["
            + "{\"id\":\"a\",\"title\":\"Today\",\"items\":["
            + "{\"id\":\"1\",\"title\":\"Open one\",\"status\":\"\"},"
            + "{\"id\":\"2\",\"title\":\"Fired one-off\",\"status\":\"completed\"},"
            + "{\"id\":\"3\",\"title\":\"Going\",\"status\":\"in_progress\"}]},"
            + "{\"id\":\"b\",\"title\":\"Old\",\"items\":["
            + "{\"id\":\"4\",\"title\":\"Gone\",\"status\":\"Archived\"},"
            + "{\"id\":\"1\",\"title\":\"Open one again\",\"status\":\"\"}]},"
            + "{\"id\":\"c\",\"title\":\"Later\",\"items\":[{\"id\":\"5\",\"title\":\"Dropped\",\"status\":\"canceled\"}]}]}";

    @Test public void activeHidesFinishedAndDuplicates() throws Exception {
        List<Object> rows = FeedView.rows(FeedParser.parse(JSON), true);
        assertEquals(3, rows.size()); // header Today, Open one, Going
        assertTrue(rows.get(0) instanceof FeedView.Header);
        assertEquals("Today", ((FeedView.Header) rows.get(0)).title);
        assertEquals(2, ((FeedView.Header) rows.get(0)).count);
        assertEquals("Open one", ((FeedParser.Item) rows.get(1)).title);
    }

    @Test public void finishedOnlySectionsAreDropped() throws Exception {
        // section c holds only a canceled item: no header, no row
        List<Object> rows = FeedView.rows(FeedParser.parse(JSON), true);
        for (Object o : rows) {
            if (o instanceof FeedView.Header) assertFalse("Later".equals(((FeedView.Header) o).title));
        }
    }

    @Test public void widgetItemsAreFlatAndActive() throws Exception {
        List<FeedParser.Item> items = FeedView.items(FeedParser.parse(JSON));
        assertEquals(2, items.size());
        for (FeedParser.Item it : items) assertFalse(FeedView.isFinished(it.status));
    }

    @Test public void collapsedGroupKeepsHeaderAndHidesItems() throws Exception {
        List<Object> rows = FeedView.rows(FeedParser.parse(JSON), true, java.util.Collections.singleton("Today"));
        assertEquals(1, rows.size());
        FeedView.Header h = (FeedView.Header) rows.get(0);
        assertEquals("Today", h.title);
        assertEquals(2, h.count); // count still shows everything the fold hides
        assertTrue(h.collapsed);
    }

    @Test public void categoryParsesAndDefaultsEmpty() throws Exception {
        FeedParser.Feed feed = FeedParser.parse(JSON);
        assertEquals("", feed.sections.get(0).items.get(0).category);
        FeedParser.Feed tagged = FeedParser.parse(
            "{\"generated_at\":\"g\",\"sections\":[{\"id\":\"a\",\"title\":\"Today\","
            + "\"items\":[{\"id\":\"i1\",\"title\":\"Task\",\"status\":\"open\",\"category\":\"Work\"}]}]}");
        assertEquals("Work", tagged.sections.get(0).items.get(0).category);
    }

    @Test public void blankStatusIsActive() {
        assertFalse(FeedView.isFinished(""));
        assertFalse(FeedView.isFinished(null));
        assertTrue(FeedView.isFinished(" Completed "));
    }

    @Test public void rowsWithoutHeadersKeepEveryActiveItem() throws Exception {
        List<Object> rows = FeedView.rows(FeedParser.parse(JSON), false);
        for (Object o : rows) assertTrue(o instanceof FeedParser.Item);
        assertEquals("two active unique items, no headers", 2, rows.size());
    }

    @Test public void itemsWithNoIdAreNeverTreatedAsDuplicates() throws Exception {
        // A feed may omit ids; two id-less rows are two different rows.
        FeedParser.Feed feed = FeedParser.parse("{\"sections\":[{\"title\":\"Today\",\"items\":["
                + "{\"title\":\"first\"},{\"id\":\"\",\"title\":\"second\"}]}]}");
        assertEquals(2, FeedView.rows(feed, false).size());
    }

    @Test public void aGroupWithABlankTitleHasNoHeaderButKeepsItsRows() throws Exception {
        FeedParser.Feed feed = FeedParser.parse("{\"sections\":["
                + "{\"title\":\"   \",\"items\":[{\"id\":\"a\",\"title\":\"One\"}]},"
                + "{\"title\":\"Today\",\"items\":[{\"id\":\"b\",\"title\":\"Two\"}]}]}");
        List<Object> rows = FeedView.rows(feed, true);
        assertEquals(3, rows.size());
        assertTrue(rows.get(0) instanceof FeedParser.Item);
        assertEquals("Today", ((FeedView.Header) rows.get(1)).title);
    }

    @Test public void aRepeatedIdIsShownOnceEvenAcrossGroups() throws Exception {
        List<Object> rows = FeedView.rows(FeedParser.parse(JSON), false);
        int seen = 0;
        for (Object o : rows) if ("Open one".equals(((FeedParser.Item) o).title)) seen++;
        assertEquals(1, seen);
    }

    @Test public void anItemWithNoIdAndABlankTitleIsStillShown() throws Exception {
        FeedParser.Feed feed = FeedParser.parse("{\"sections\":[{\"items\":[{\"id\":\"\",\"title\":\"One\"}]}]}");
        // the section has no title at all: its rows appear without a header
        assertEquals(1, FeedView.rows(feed, true).size());
        FeedParser.Feed blank = FeedParser.parse("{\"sections\":[{\"title\":\"   \",\"items\":"
                + "[{\"title\":\"no id\"},{\"title\":\"no id either\"}]}]}");
        assertEquals(2, FeedView.items(blank).size());
    }

    @Test public void anItemWithoutAnyIdIsNotTreatedAsASeenDuplicate() {
        FeedParser.Item first = new FeedParser.Item();
        first.title = "no id at all";
        FeedParser.Item second = new FeedParser.Item();
        second.title = "still no id";
        FeedParser.Section section = new FeedParser.Section();
        section.title = "Today";
        section.items.add(first);
        section.items.add(second);
        FeedParser.Feed feed = new FeedParser.Feed();
        feed.sections.add(section);
        assertEquals(2, FeedView.items(feed).size());
    }
}
