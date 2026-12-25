package com.vanipy.tindak;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/**
 * Everything the phone remembers: the pairing key, the two feed addresses, the
 * cached list per mode, the two sync ages, the collapsed groups and the
 * demo/real switch.
 *
 * Two rules drive most of this. A fetch is bound to the mode it started in, so
 * a switch mid-fetch cannot redirect a late response into the other list. And
 * the first switch to two feeds keeps the old cache in a recovery slot instead
 * of throwing it away, because at that moment the app cannot know which feed
 * the cache came from.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 32)
public class PrefsTest {
    private static final String REAL = "https://friend.github.io/tindak-feed/feed.txt";
    private static final String DEMO = "https://friend.github.io/tindak-feed/demo.txt";
    private Context c;
    private SharedPreferences prefs;

    @Before
    public void setUp() {
        c = RuntimeEnvironment.getApplication();
        prefs = c.getSharedPreferences("tindak_widget", Context.MODE_PRIVATE);
        prefs.edit().clear().commit();
    }

    @Test
    public void aFetchIsBoundToTheModeItStartedIn() {
        Context captured = Prefs.captureFeed(c);
        assertTrue(Prefs.isCurrentFeed(captured));
        assertFalse(Prefs.isDemo(captured));
        Prefs.configureRealFeed(c, REAL, false);
        assertFalse("a mode change invalidates the fetch that started before it",
                Prefs.isCurrentFeed(captured));
        assertTrue("a plain context is always current", Prefs.isCurrentFeed(c));
    }

    @Test
    public void aDemoSwitchWithoutAnEpochBumpStillInvalidatesAFetch() {
        // Belt and braces: the epoch covers ordering, the mode flag covers a
        // write that skipped it. Either one changing must stop a late response.
        Context captured = Prefs.captureFeed(c);
        prefs.edit().putBoolean("demo_mode", true).commit();
        assertFalse(Prefs.isCurrentFeed(captured));
    }

    @Test
    public void theFirstTwoFeedSetupKeepsTheOldCacheInARecoverySlot() {
        prefs.edit()
                .putString("feed", "{\"sections\":[]}")
                .putLong("feed_at", 111L)
                .putString("feed_gen", "2026-12-01T00:00:00Z")
                .putLong("check_at", 222L)
                .commit();
        Prefs.configureFeeds(c, REAL, DEMO, true);
        assertEquals("{\"sections\":[]}", prefs.getString("legacy_feed", null));
        assertEquals(111L, prefs.getLong("legacy_feed_at", 0));
        assertEquals(222L, prefs.getLong("legacy_check_at", 0));
        assertEquals("the old cache is also the demo list when it was the demo",
                "{\"sections\":[]}", prefs.getString("demo_feed", null));
        assertNull("the real slot starts empty", prefs.getString("feed", null));
        assertTrue(Prefs.isDemo(c));
        assertTrue(Prefs.dualConfigured(c));
        assertEquals(REAL, Prefs.realUrl(c));
        assertEquals(DEMO, Prefs.demoUrl(c));
    }

    @Test
    public void aFirstSetupOfARealFeedOnlyKeepsTheOldCache() {
        prefs.edit().putString("feed", "{\"sections\":[]}").commit();
        Prefs.configureFeeds(c, REAL, DEMO, false);
        assertEquals("{\"sections\":[]}", prefs.getString("legacy_feed", null));
        assertNull(prefs.getString("demo_feed", null));
        assertFalse(Prefs.isDemo(c));
    }

    @Test
    public void changingAnAddressDropsOnlyThatSidesCache() {
        Prefs.configureFeeds(c, REAL, DEMO, false);
        prefs.edit()
                .putString("feed", "{\"sections\":[]}")
                .putString("demo_feed", "{\"sections\":[]}")
                .commit();
        Prefs.configureFeeds(c, REAL, "https://friend.github.io/tindak-feed/demo2.txt", false);
        assertEquals("the unchanged real address keeps its cache", "{\"sections\":[]}", prefs.getString("feed", null));
        assertNull("the new demo address starts clean", prefs.getString("demo_feed", null));
        Prefs.configureFeeds(c, "https://friend.github.io/tindak-feed/real2.txt", "https://friend.github.io/tindak-feed/demo2.txt", false);
        assertNull(prefs.getString("feed", null));
    }

    @Test
    public void savingARealAddressFirstTimeKeepsTheOldCacheAndBundlesTheDemo() {
        prefs.edit()
                .putString("feed", "{\"sections\":[]}")
                .putLong("feed_at", 111L)
                .putString("demo_feed", "{\"sections\":[]}")
                .putString("demo_status", "old demo")
                .commit();
        Prefs.configureRealFeed(c, REAL, true);
        assertEquals("{\"sections\":[]}", prefs.getString("legacy_feed", null));
        assertNull(prefs.getString("feed", null));
        assertEquals(REAL, Prefs.realUrl(c));
        // the bundled demo replaces the old one, and the old one is kept aside
        assertEquals(DemoFeed.BUILT_IN, prefs.getString("demo_feed", null));
        assertEquals("{\"sections\":[]}", prefs.getString("external_demo_feed", null));
        assertEquals("old demo", prefs.getString("external_demo_status", null));
        assertTrue(Prefs.builtInDemo(c));
    }

    @Test
    public void savingARealAddressOnAnUpgradedInstallLeavesTheCacheAlone() {
        Prefs.configureFeeds(c, REAL, DEMO, false);
        Prefs.saveFeed(c, "{\"sections\":[]}", "2026-12-01T00:00:00Z");
        Prefs.configureRealFeed(c, REAL, true);
        assertEquals("a second save must not clear a cache it already owns",
                "{\"sections\":[]}", Prefs.feed(c));
    }

    @Test
    public void theModeSwitchNeedsBothAddressesOrTheBundledDemo() {
        assertFalse("nothing configured: no switch to make", Prefs.setDemo(c, true));
        Prefs.configureRealFeed(c, REAL, false);
        assertTrue("the bundled demo makes demo mode available on its own", Prefs.setDemo(c, true));
        assertTrue(Prefs.isDemo(c));
        assertTrue(Prefs.setDemo(c, false));
        assertFalse(Prefs.isDemo(c));
    }

    @Test
    public void collapsedGroupsAreRememberedPerModeAndToggle() {
        assertTrue(Prefs.collapsedGroups(c).isEmpty());
        Prefs.toggleCollapsed(c, "Today");
        assertTrue(Prefs.collapsedGroups(c).contains("Today"));
        Prefs.toggleCollapsed(c, "Today");
        assertFalse(Prefs.collapsedGroups(c).contains("Today"));
        // a collapsed group is remembered separately for the demo list
        Prefs.configureRealFeed(c, REAL, false);
        Prefs.toggleCollapsed(c, "Today");
        Prefs.setDemo(c, true);
        assertFalse("the demo list keeps its own folds", Prefs.collapsedGroups(c).contains("Today"));
    }

    @Test
    public void theCachedListIsReadPerModeAndOnlySyntheticInDemoMode() {
        Prefs.configureRealFeed(c, REAL, false);
        String realList = "{\"sections\":[{\"title\":\"Real\",\"items\":[]}]}";
        Prefs.saveFeed(c, realList, null);
        assertEquals(realList, Prefs.feed(c));
        assertEquals("", Prefs.feedGen(c));
        // demo mode shows the bundled list; a real list that ended up in the
        // demo slot is refused rather than shown under a demo label
        Prefs.setDemo(c, true);
        assertTrue(Prefs.feed(c).contains("DEMO - Reminders"));
        prefs.edit().putString("demo_feed", realList).commit();
        assertEquals("a real list is never shown under the demo label", null, Prefs.feed(c));
        prefs.edit().putString("demo_feed",
                "{\"sections\":[{\"title\":\"DEMO - Reminders\",\"items\":[{\"id\":\"demo-one\"}]}]}").commit();
        assertTrue(Prefs.feed(c).contains("DEMO - Reminders"));
    }

    @Test
    public void repairClearsBothSlotsAndKeepsTheBundledDemo() {
        Prefs.configureRealFeed(c, REAL, false);
        Prefs.saveFeed(c, "{\"sections\":[]}", "2026-12-01T00:00:00Z");
        Prefs.saveCheck(c);
        Prefs.resetForRepair(c);
        assertNull(Prefs.feed(c));
        assertEquals(0, Prefs.feedAt(c));
        assertEquals(0, Prefs.checkAt(c));
        assertEquals("pairing pending: send the new public key to your assistant's WhatsApp chat", Prefs.status(c));
        assertTrue(Prefs.builtInDemo(c));
        assertEquals(DemoFeed.BUILT_IN, prefs.getString("demo_feed", null));
    }

    @Test
    public void repairOnAPhoneWithoutTheBundledDemoLeavesItOff() {
        Prefs.saveFeed(c, "{\"sections\":[]}", "2026-12-01T00:00:00Z");
        Prefs.resetForRepair(c);
        assertFalse(Prefs.builtInDemo(c));
    }

    @Test
    public void aFailedAttemptRecordsItsReasonAndKeepsTheLastSuccess() {
        Prefs.saveCheck(c);
        long success = Prefs.checkAt(c);
        Prefs.saveCheckFailure(c, "timed out");
        assertEquals(success, Prefs.checkAt(c));
        assertEquals("timed out", Prefs.checkError(c));
        assertTrue(Prefs.checkAttemptAt(c) >= success);
        Prefs.saveCheckFailure(c, null);
        assertEquals("a failure without a reason still records the attempt", "", Prefs.checkError(c));
        Prefs.saveCheck(c);
        assertEquals("a success clears the failure", "", Prefs.checkError(c));
    }

    @Test
    public void thePairingKeyAndAddressAreRemembered() {
        assertFalse(Prefs.isPaired(c));
        assertNull(Prefs.privateKey(c));
        Prefs.saveKeys(c, "private", "public");
        assertTrue(Prefs.isPaired(c));
        assertEquals("private", Prefs.privateKey(c));
        assertEquals("public", Prefs.publicKey(c));
        assertEquals("", Prefs.feedUrl(c));
        Prefs.saveFeedUrl(c, "  https://example.org/feed.txt  ");
        assertEquals("a pasted address is trimmed", "https://example.org/feed.txt", Prefs.feedUrl(c));
        Prefs.saveFeedUrl(c, null);
        assertEquals("", Prefs.feedUrl(c));
    }

    @Test
    public void theInstallSessionIsDurableUntilCleared() {
        assertEquals(-1, Prefs.installSession(c));
        Prefs.saveInstallSession(c, 42);
        assertEquals(42, Prefs.installSession(c));
        Prefs.clearInstallSession(c);
        assertEquals(-1, Prefs.installSession(c));
    }

    @Test
    public void theStatusStartsAsNeverSynced() {
        assertEquals("never synced", Prefs.status(c));
        Prefs.saveStatus(c, "synced just now");
        assertEquals("synced just now", Prefs.status(c));
    }

    @Test
    public void everyStoredSyncAgeStartsAtZero() {
        assertEquals(0, Prefs.feedAt(c));
        assertEquals(0, Prefs.checkAt(c));
        assertEquals(0, Prefs.checkAttemptAt(c));
        assertEquals("", Prefs.checkError(c));
        assertEquals("", Prefs.feedGen(c));
        assertNull(Prefs.feed(c));
        assertFalse(Prefs.dualConfigured(c));
        assertEquals("", Prefs.realUrl(c));
        assertEquals("", Prefs.demoUrl(c));
        assertFalse(Prefs.builtInDemo(c));
    }

    @Test
    public void theModeSwitchRefusesEachIncompleteSetup() {
        // Two feeds are needed for a switch; the guard names each missing half.
        Prefs.configureFeeds(c, "", DEMO, false);
        assertFalse("no real address", Prefs.setDemo(c, true));
        Prefs.configureFeeds(c, REAL, "", false);
        assertFalse("no demo address", Prefs.setDemo(c, true));
        Prefs.configureFeeds(c, REAL, DEMO, false);
        assertTrue(Prefs.setDemo(c, true));
    }
}
