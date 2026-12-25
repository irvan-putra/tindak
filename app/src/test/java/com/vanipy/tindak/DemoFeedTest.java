package com.vanipy.tindak;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * The accidental-real-feed guard. Demo mode may only show the bundled
 * synthetic list, and the test for "is this the bundled list" is deliberately
 * strict: every group title starts with "DEMO - " and every item id with
 * "demo-". Anything else is treated as a real list and refused, so a demo
 * switch can never be the reason a real reminder ends up on screen under a
 * demo label.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 32)
public class DemoFeedTest {
    @Test
    public void theBundledFeedIsSynthetic() {
        assertTrue(DemoFeed.isSynthetic(DemoFeed.BUILT_IN));
    }

    @Test
    public void aFeedWithNoSectionsIsNotSynthetic() {
        assertFalse(DemoFeed.isSynthetic("{\"sections\":[]}"));
        assertFalse(DemoFeed.isSynthetic("{}"));
    }

    @Test
    public void aGroupTitleWithoutTheDemoPrefixIsNotSynthetic() {
        assertFalse(DemoFeed.isSynthetic("{\"sections\":[{\"title\":\"Reminders\","
                + "\"items\":[{\"id\":\"demo-one\",\"title\":\"Demo\"}]}]}"));
    }

    @Test
    public void anItemWithoutTheDemoIdPrefixIsNotSynthetic() {
        assertFalse(DemoFeed.isSynthetic("{\"sections\":[{\"title\":\"DEMO - Reminders\","
                + "\"items\":[{\"id\":\"reminder-1\",\"title\":\"Water the plants\"}]}]}"));
    }

    @Test
    public void aLabelledSyntheticFeedIsAccepted() {
        assertTrue(DemoFeed.isSynthetic("{\"sections\":[{\"title\":\"DEMO - Reminders\","
                + "\"items\":[{\"id\":\"demo-one\"},{\"id\":\"demo-two\"}]},"
                + "{\"title\":\"DEMO - Tasks\",\"items\":[{\"id\":\"demo-three\"}]}]}"));
    }

    @Test
    public void nothingAndGarbageAreNotSynthetic() {
        assertFalse(DemoFeed.isSynthetic(null));
        assertFalse(DemoFeed.isSynthetic("not json at all"));
    }

    @Test
    public void theBundledFeedCarriesNoRealData() throws Exception {
        // The bundled list is compiled into a public app: it must stay
        // fictional, so no address, no key, no reminder of his.
        FeedParser.Feed feed = FeedParser.parse(DemoFeed.BUILT_IN);
        assertEquals(2, feed.sections.size());
        for (FeedParser.Section section : feed.sections) {
            assertTrue(section.title.startsWith("DEMO - "));
            for (FeedParser.Item item : section.items) {
                assertTrue(item.id.startsWith("demo-"));
                assertTrue(item.title.startsWith("DEMO: "));
            }
        }
    }
}
