package com.vanipy.tindak;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.json.JSONException;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * Reading the decrypted feed. Every field but the section and item lists is
 * optional: a feed that omits them must read as empty, not fail the sync, so
 * one publisher change cannot strand a phone with an old list.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 32)
public class FeedParserTest {
    @Test
    public void everyFieldIsReadFromTheFeed() throws Exception {
        FeedParser.Feed feed = FeedParser.parse("{\"generated_at\":\"2026-12-25T05:00:00Z\",\"sections\":["
                + "{\"id\":\"s1\",\"title\":\"Today\",\"items\":[{\"id\":\"i1\",\"title\":\"One\",\"note\":\"a note\","
                + "\"status\":\"open\",\"category\":\"Work\",\"when\":\"2026-12-26\"}]}]}");
        assertEquals("2026-12-25T05:00:00Z", feed.generatedAt);
        FeedParser.Section section = feed.sections.get(0);
        assertEquals("s1", section.id);
        assertEquals("Today", section.title);
        FeedParser.Item item = section.items.get(0);
        assertEquals("i1", item.id);
        assertEquals("One", item.title);
        assertEquals("a note", item.note);
        assertEquals("open", item.status);
        assertEquals("Work", item.category);
        assertEquals("2026-12-26", item.when);
    }

    @Test
    public void absentFieldsReadAsEmpty() throws Exception {
        FeedParser.Feed feed = FeedParser.parse("{\"sections\":[{\"items\":[{},{}]}]}");
        assertEquals("", feed.generatedAt);
        FeedParser.Section section = feed.sections.get(0);
        assertEquals("", section.id);
        assertEquals("", section.title);
        assertEquals(2, section.items.size());
        for (FeedParser.Item item : section.items) {
            assertEquals("", item.id);
            assertEquals("", item.title);
            assertEquals("", item.note);
            assertEquals("", item.status);
            assertEquals("", item.category);
            assertEquals("", item.when);
        }
    }

    @Test
    public void aSectionWithoutItemsIsEmptyNotMissing() throws Exception {
        FeedParser.Feed feed = FeedParser.parse("{\"sections\":[{\"id\":\"s1\",\"title\":\"Today\"}]}");
        assertEquals(1, feed.sections.size());
        assertTrue(feed.sections.get(0).items.isEmpty());
    }

    @Test
    public void aFeedWithoutSectionsIsEmptyNotMissing() throws Exception {
        FeedParser.Feed feed = FeedParser.parse("{\"generated_at\":\"2026-12-25T05:00:00Z\"}");
        assertTrue(feed.sections.isEmpty());
    }

    @Test
    public void plaintextThatIsNotJsonFails() {
        assertThrows(JSONException.class, () -> FeedParser.parse("not json at all"));
    }
}
