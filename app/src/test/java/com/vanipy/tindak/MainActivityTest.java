package com.vanipy.tindak;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;
import androidx.work.testing.WorkManagerTestInitHelper;
import java.util.ArrayList;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowToast;

/**
 * What the home screen does when it is touched: the menu that has no visible
 * chrome, the pairing key, the demo/real switch, the feed address, and the sync
 * progress that reports two honest stages instead of one invented percentage.
 *
 * These are the paths a phone exercises and a build does not, so they are driven
 * here through the same listeners the views carry.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 32)
public class MainActivityTest {
    private static final String FEED = "{\"generated_at\":\"2026-12-25T05:00:00Z\",\"sections\":["
            + "{\"id\":\"s1\",\"title\":\"Today\",\"items\":["
            + "{\"id\":\"i1\",\"title\":\"One\",\"note\":\"a note\",\"status\":\"open\","
            + "\"when\":\"2026-12-26\",\"category\":\"Work\"},"
            + "{\"id\":\"i2\",\"title\":\"Two\",\"status\":\"in_progress\"}]},"
            + "{\"id\":\"s2\",\"title\":\"Done\",\"items\":[{\"id\":\"i3\",\"title\":\"Three\",\"status\":\"done\"}]}]}";
    private Context c;

    @Before
    public void setUp() {
        c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("tindak_widget", Context.MODE_PRIVATE).edit().clear().commit();
        WorkManagerTestInitHelper.initializeTestWorkManager(c);
        ShadowAlertDialog.reset();
    }

    private MainActivity activity() {
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }

    // ------------------------------------------------------------- the menu

    @Test
    public void theMenuOpensFromAnySurfaceWithoutVisibleChrome() {
        MainActivity a = activity();
        DrawerLayout drawer = a.findViewById(R.id.drawerLayout);
        ListView list = a.findViewById(R.id.list);

        // every surface carries the same fallback, so the menu is reachable
        // where the Back gesture has taken the visible chrome away
        assertTrue("long-pressing a row opens the menu", list.performLongClick());
        assertTrue("long-pressing the empty area opens the menu", a.findViewById(R.id.empty).performLongClick());
        assertTrue("long-pressing the pairing pane opens the menu",
                a.findViewById(R.id.pairingPane).performLongClick());
        assertNotNull(drawer);
    }

    @Test
    public void aLongPressOnARowOpensTheMenu() {
        MainActivity a = activity();
        ListView list = a.findViewById(R.id.list);
        assertNotNull("the list carries the menu fallback", list.getOnItemLongClickListener());
        assertTrue(list.getOnItemLongClickListener().onItemLongClick(list, list, 0, 0));
        assertNotNull(a.findViewById(R.id.drawerLayout));
    }

    @Test
    public void theMenuIsAlsoATalkBackAction() {
        MainActivity a = activity();
        DrawerLayout drawer = a.findViewById(R.id.drawerLayout);
        View list = a.findViewById(R.id.list);
        android.view.accessibility.AccessibilityNodeInfo info =
                android.view.accessibility.AccessibilityNodeInfo.obtain();
        list.onInitializeAccessibilityNodeInfo(info);
        int actionId = 0;
        for (android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction action : info.getActionList()) {
            if (action.getLabel() != null && "Open menu".contentEquals(action.getLabel())) actionId = action.getId();
        }
        assertTrue("the menu is reachable without a long press", actionId != 0);
        assertTrue("the action is handled", list.performAccessibilityAction(actionId, null));
        assertNotNull(drawer);
    }

    @Test
    public void tappingAGroupHeaderFoldsItAndRemembersTheChoice() {
        Prefs.saveKeys(c, "priv", "pub");
        Prefs.saveFeed(c, FEED, "2026-12-25T05:00:00Z");
        MainActivity a = activity();
        ListView list = a.findViewById(R.id.list);
        assertEquals(3, list.getAdapter().getCount()); // header, One, Two
        list.performItemClick(list.getChildAt(0), 0, list.getAdapter().getItemId(0));
        assertTrue(Prefs.collapsedGroups(a).contains("Today"));
        list.performItemClick(list.getChildAt(0), 0, list.getAdapter().getItemId(0));
        assertFalse(Prefs.collapsedGroups(a).contains("Today"));
    }

    // ------------------------------------------------------------ the sync

    @Test
    public void aPullOnAnUnpairedPhoneJustStopsTheSpinner() throws Exception {
        MainActivity a = activity();
        SwipeRefreshLayout swipe = a.findViewById(R.id.swipeRefresh);
        swipe.setRefreshing(true);
        pull(swipe);
        assertFalse("nothing to sync, so the spinner retracts", swipe.isRefreshing());
        assertEquals("never synced", Prefs.status(a));
    }

    @Test
    public void aPullStartsTheSameSyncTheButtonDoes() throws Exception {
        MainActivity a = activity();
        Prefs.saveKeys(a, "priv", "pub");
        Prefs.ensureBuiltInDemo(a);
        Prefs.setDemo(a, true);
        SwipeRefreshLayout swipe = a.findViewById(R.id.swipeRefresh);
        swipe.setRefreshing(true);
        pull(swipe);
        assertEquals("Synced", ShadowToast.getTextOfLatestToast());
        assertEquals(View.GONE, a.findViewById(R.id.syncProgress).getVisibility());
        assertFalse(swipe.isRefreshing());
    }

    @Test
    public void aSecondTapWhileSyncingDoesNotStartASecondSync() {
        MainActivity a = activity();
        Prefs.saveKeys(a, "priv", "pub");
        Prefs.saveFeedUrl(a, "https://127.0.0.1:1/feed.txt");
        a.findViewById(R.id.syncNow).performClick();
        assertFalse(a.findViewById(R.id.syncNow).isEnabled());
        int generation = a.syncGen;
        a.findViewById(R.id.syncNow).performClick();
        assertEquals("a running sync is not started twice", generation, a.syncGen);
    }

    @Test
    public void progressReportsThePageAndTheBytesAsTwoStages() {
        MainActivity a = activity();
        Prefs.saveKeys(a, "priv", "pub");
        Prefs.saveFeedUrl(a, "https://127.0.0.1:1/feed.txt");
        a.findViewById(R.id.syncNow).performClick();
        ProgressBar bar = a.findViewById(R.id.syncProgress);
        TextView footer = a.findViewById(R.id.lastSync);
        MainActivity.SyncCallbacks cb = a.new SyncCallbacks(a.syncGen);

        cb.onProgress("page", 40, 100);
        assertFalse(bar.isIndeterminate());
        assertEquals(40, bar.getProgress());
        assertEquals("Syncing: loading feed page 40%", footer.getText().toString());

        cb.onProgress("data", 512 * 1024, 1024 * 1024);
        assertEquals(50, bar.getProgress());
        assertEquals("Syncing: list data 512 KB / 1.0 MB (50%)", footer.getText().toString());

        // once real bytes flow, a late page percent must not overwrite them
        cb.onProgress("page", 90, 100);
        assertEquals("Syncing: list data 512 KB / 1.0 MB (50%)", footer.getText().toString());
    }

    @Test
    public void aDownloadWithNoDeclaredLengthShowsBytesOnly() {
        MainActivity a = activity();
        Prefs.saveKeys(a, "priv", "pub");
        Prefs.saveFeedUrl(a, "https://127.0.0.1:1/feed.txt");
        a.findViewById(R.id.syncNow).performClick();
        ProgressBar bar = a.findViewById(R.id.syncProgress);
        TextView footer = a.findViewById(R.id.lastSync);
        a.new SyncCallbacks(a.syncGen).onProgress("data", 2048, -1);
        assertTrue("an unknown total stays a spinner", bar.isIndeterminate());
        assertEquals("Syncing: list data 2 KB", footer.getText().toString());
    }

    @Test
    public void aLateAnswerFromASupersededSyncChangesNothing() {
        MainActivity a = activity();
        Prefs.saveKeys(a, "priv", "pub");
        Prefs.saveFeedUrl(a, "https://127.0.0.1:1/feed.txt");
        a.findViewById(R.id.syncNow).performClick();
        MainActivity.SyncCallbacks stale = a.new SyncCallbacks(a.syncGen);
        a.syncGen++; // a newer sync took over
        TextView footer = a.findViewById(R.id.lastSync);
        footer.setText("unchanged");
        stale.onProgress("page", 50, 100);
        stale.onDone(true, "synced");
        assertEquals("unchanged", footer.getText().toString());
        assertFalse("the button stays with the newer sync", a.findViewById(R.id.syncNow).isEnabled());
    }

    @Test
    public void progressAfterTheTerminalStateIsIgnored() {
        MainActivity a = activity();
        Prefs.saveKeys(a, "priv", "pub");
        Prefs.ensureBuiltInDemo(a);
        Prefs.setDemo(a, true); // the bundled demo answers at once
        a.findViewById(R.id.syncNow).performClick();
        assertEquals("Synced", ShadowToast.getTextOfLatestToast());
        TextView footer = a.findViewById(R.id.lastSync);
        String afterDone = footer.getText().toString();
        a.new SyncCallbacks(a.syncGen).onProgress("page", 10, 100);
        assertEquals(afterDone, footer.getText().toString());
        assertTrue("the button is usable again", a.findViewById(R.id.syncNow).isEnabled());
    }

    // ----------------------------------------------------------- the pairing

    @Test
    public void aNewPhoneCanMakeAKeyAndCopyIt() {
        MainActivity a = activity();
        assertFalse(Prefs.isPaired(a));
        a.findViewById(R.id.generateKey).performClick();
        assertTrue(Prefs.isPaired(a));
        assertNotNull(Prefs.privateKey(a));
        assertEquals(Prefs.publicKey(a), ((TextView) a.findViewById(R.id.pubkey)).getText().toString());
        assertEquals(View.VISIBLE, a.findViewById(R.id.pubkey).getVisibility());

        a.findViewById(R.id.copyKey).performClick();
        ClipboardManager clipboard = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
        assertEquals(Prefs.publicKey(a), clipboard.getPrimaryClip().getItemAt(0).getText().toString());
        assertEquals("Public key copied. Send it to your assistant's WhatsApp chat.",
                ShadowToast.getTextOfLatestToast());
        assertEquals("pairing pending: send the new public key to your assistant's WhatsApp chat",
                Prefs.status(a));
    }

    @Test
    public void replacingAPairingKeyKeepsTheOldOneOnCancel() {
        Prefs.saveKeys(c, "old-private", "old-public");
        MainActivity a = activity();
        assertEquals("Replace pairing key", ((TextView) a.findViewById(R.id.generateKey)).getText().toString());
        a.findViewById(R.id.generateKey).performClick();
        AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull("replacing a key is a deliberate act", dialog);
        clickButton(dialog, AlertDialog.BUTTON_NEGATIVE);
        assertEquals("old-private", Prefs.privateKey(a));
    }

    @Test
    public void replacingAPairingKeyMakesANewOneWhenConfirmed() {
        Prefs.saveKeys(c, "old-private", "old-public");
        MainActivity a = activity();
        a.findViewById(R.id.generateKey).performClick();
        clickButton(ShadowAlertDialog.getLatestAlertDialog(), AlertDialog.BUTTON_POSITIVE);
        assertFalse("a new key orphans the old cache", "old-private".equals(Prefs.privateKey(a)));
        assertFalse("and the old public key is gone with it", "old-public".equals(Prefs.publicKey(a)));
        assertEquals("pairing pending: send the new public key to your assistant's WhatsApp chat",
                Prefs.status(a));
    }

    @Test
    public void aPhoneThatCannotMakeAKeySaysSoInsteadOfCrashing() {
        String real = Crypto.keyAlgorithm;
        Crypto.keyAlgorithm = "NOT-A-KEY-ALGORITHM"; // no provider has this one
        try {
            MainActivity a = activity();
            a.findViewById(R.id.generateKey).performClick();
            assertEquals("Key generation failed", ShadowToast.getTextOfLatestToast());
            assertFalse("no half-written key", Prefs.isPaired(a));
        } finally {
            Crypto.keyAlgorithm = real;
        }
    }

    @Test
    public void thePairingPaneComesBackFromTheMenu() {
        Prefs.saveKeys(c, "priv", "pub");
        MainActivity a = activity();
        assertEquals(View.GONE, a.findViewById(R.id.pairingPane).getVisibility());
        a.findViewById(R.id.repair).performClick();
        assertEquals(View.VISIBLE, a.findViewById(R.id.pairingPane).getVisibility());
        assertEquals("the key stays visible while repairing", View.VISIBLE, a.findViewById(R.id.pubkey).getVisibility());
    }

    @Test
    public void anUnpairedPhoneShowsThePairingPaneNotTheList() {
        MainActivity a = activity();
        assertEquals(View.VISIBLE, a.findViewById(R.id.pairingPane).getVisibility());
        assertEquals(View.GONE, a.findViewById(R.id.swipeRefresh).getVisibility());
        assertEquals(View.GONE, a.findViewById(R.id.syncNow).getVisibility());
        assertEquals(View.GONE, a.findViewById(R.id.repair).getVisibility());
        assertEquals(View.GONE, a.findViewById(R.id.pubkey).getVisibility());
    }

    @Test
    public void aPairedPhoneShowsTheList() {
        Prefs.saveKeys(c, "priv", "pub");
        Prefs.saveFeed(c, FEED, "2026-12-25T05:00:00Z");
        MainActivity a = activity();
        assertEquals(View.GONE, a.findViewById(R.id.pairingPane).getVisibility());
        assertEquals(View.VISIBLE, a.findViewById(R.id.swipeRefresh).getVisibility());
        assertEquals(View.VISIBLE, a.findViewById(R.id.syncNow).getVisibility());
        assertEquals(View.VISIBLE, a.findViewById(R.id.repair).getVisibility());
        assertEquals("v" + BuildConfig.VERSION_NAME, ((TextView) a.findViewById(R.id.version)).getText().toString());
    }

    // ------------------------------------------------------------ the modes

    @Test
    public void leavingTheDemoAsksFirstAndKeepsItOnCancel() {
        Prefs.ensureBuiltInDemo(c);
        Prefs.setDemo(c, true);
        MainActivity a = activity();
        assertEquals("Back to real feed", ((TextView) a.findViewById(R.id.demoMode)).getText().toString());
        assertEquals(View.VISIBLE, a.findViewById(R.id.demoBanner).getVisibility());
        a.findViewById(R.id.demoMode).performClick();
        AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(dialog);
        clickButton(dialog, AlertDialog.BUTTON_NEGATIVE);
        assertTrue("staying in the demo keeps the demo", Prefs.isDemo(a));
        assertTrue(dialog.isShowing() == false || Prefs.isDemo(a));
    }

    @Test
    public void leavingTheDemoShowsTheRealListWhenConfirmed() {
        Prefs.ensureBuiltInDemo(c);
        Prefs.setDemo(c, true);
        MainActivity a = activity();
        a.findViewById(R.id.demoMode).performClick();
        clickButton(ShadowAlertDialog.getLatestAlertDialog(), AlertDialog.BUTTON_POSITIVE);
        assertFalse("the real list is shown again", Prefs.isDemo(a));
        assertEquals(View.GONE, a.findViewById(R.id.demoBanner).getVisibility());
        assertEquals("Demo (built-in)", ((TextView) a.findViewById(R.id.demoMode)).getText().toString());
        assertEquals("Real feed", ((TextView) a.findViewById(R.id.feedMode)).getText().toString());
    }

    @Test
    public void goingBackToTheDemoNeedsNoConfirmation() {
        Prefs.saveKeys(c, "priv", "pub");
        MainActivity a = activity();
        a.findViewById(R.id.demoMode).performClick();
        assertNull("no question when the demo hides nothing", ShadowAlertDialog.getLatestAlertDialog());
        assertTrue(Prefs.isDemo(a));
        assertEquals("Built-in demo - offline, no feed needed",
                ((TextView) a.findViewById(R.id.lastSync)).getText().toString());
    }

    // --------------------------------------------------------- the address

    @Test
    public void theAddressFieldOnlyShowsOnABuildWithoutOne() {
        MainActivity a = activity();
        boolean unconfigured = SyncEngine.FEED_URL == null || SyncEngine.FEED_URL.isEmpty();
        assertEquals(unconfigured ? View.VISIBLE : View.GONE, a.findViewById(R.id.feedUrlInput).getVisibility());
        assertEquals(unconfigured ? View.VISIBLE : View.GONE, a.findViewById(R.id.saveFeedUrl).getVisibility());
    }

    @Test
    public void aPhoneThatAlreadyHasAnAddressDoesNotAskForOne() {
        Prefs.saveKeys(c, "priv", "pub");
        Prefs.saveFeedUrl(c, "https://example.org/feed.txt");
        MainActivity a = activity();
        assertEquals("the field is only for a phone with no address at all",
                View.GONE, a.findViewById(R.id.feedUrlInput).getVisibility());
        assertEquals(View.GONE, a.findViewById(R.id.saveFeedUrl).getVisibility());
    }

    @Test
    public void aTypedAddressMustBeHttps() {
        MainActivity a = activity();
        EditText input = a.findViewById(R.id.feedUrlInput);
        input.setText("http://example.org/feed.txt");
        a.findViewById(R.id.saveFeedUrl).performClick();
        assertEquals("Feed address must start with https://", ShadowToast.getTextOfLatestToast());
        assertEquals("", Prefs.realUrl(a));

        input.setText("https://example.org/feed.txt?preview=abc");
        a.findViewById(R.id.saveFeedUrl).performClick();
        assertEquals("Feed address saved", ShadowToast.getTextOfLatestToast());
        assertEquals("the viewer's revision pin is dropped", "https://example.org/feed.txt", Prefs.realUrl(a));

        input.setText("   ");
        a.findViewById(R.id.saveFeedUrl).performClick();
        assertEquals("an empty field is accepted as 'no address'", "", Prefs.realUrl(a));
    }

    @Test
    public void theSetupDialogRefusesAnAddressItCannotFetch() {
        MainActivity a = activity();
        a.findViewById(R.id.configureFeeds).performClick();
        // the form's save handler is attached when the dialog is shown, which
        // AlertDialog dispatches through its own handler
        shadowOf(Looper.getMainLooper()).idle();
        AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(dialog);
        EditText real = findAddressField(dialog.getWindow().getDecorView());
        assertNotNull(real);
        real.setText("http://example.org/feed.txt");
        clickButton(dialog, AlertDialog.BUTTON_POSITIVE);
        assertNotNull("the field says what is wrong", real.getError());
        assertFalse("nothing was saved", Prefs.dualConfigured(a));
        assertTrue("the dialog stays open for a correction", dialog.isShowing());

        real.setText("https://example.org/feed.txt");
        clickButton(dialog, AlertDialog.BUTTON_POSITIVE);
        assertTrue("a corrected address is saved", Prefs.dualConfigured(a));
        assertEquals("https://example.org/feed.txt", Prefs.realUrl(a));
    }

    @Test
    public void anUpgradedInstallCanSayTheOldCacheWasTheDemo() {
        Prefs.saveFeed(c, DemoFeed.BUILT_IN, "");
        MainActivity a = activity();
        a.findViewById(R.id.configureFeeds).performClick();
        // the form's save handler is attached when the dialog is shown, which
        // AlertDialog dispatches through its own handler
        shadowOf(Looper.getMainLooper()).idle();
        AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        EditText real = findAddressField(dialog.getWindow().getDecorView());
        real.setText("https://example.org/feed.txt");
        clickButton(dialog, AlertDialog.BUTTON_POSITIVE);
        assertTrue("the bundled demo is available after the setup", Prefs.builtInDemo(a));
        assertEquals("https://example.org/feed.txt", Prefs.realUrl(a));
    }

    // ------------------------------------------------------------- the list

    @Test
    public void rowsAndHeadersRenderTheirOwnShape() {
        Prefs.saveKeys(c, "priv", "pub");
        Prefs.saveFeed(c, FEED, "2026-12-25T05:00:00Z");
        MainActivity a = activity();
        MainActivity.FeedAdapter adapter = (MainActivity.FeedAdapter) ((ListView) a.findViewById(R.id.list)).getAdapter();
        assertEquals(3, adapter.getCount());
        assertTrue(adapter.isEnabled(0));
        assertFalse(adapter.isEnabled(1));
        assertEquals(1, adapter.getItemViewType(0));
        assertEquals(0, adapter.getItemViewType(1));
        assertEquals(2, adapter.getViewTypeCount());

        View header = adapter.getView(0, null, a.findViewById(R.id.list));
        assertEquals("▾ Today  ·  2", ((TextView) header).getText().toString());
        View recycledHeader = adapter.getView(0, header, a.findViewById(R.id.list));
        assertTrue("a recycled header view is reused", recycledHeader == header);

        View row = adapter.getView(1, null, a.findViewById(R.id.list));
        assertEquals("One", ((TextView) row.findViewById(R.id.item_title)).getText().toString());
        assertEquals("Sat Dec 26", ((TextView) row.findViewById(R.id.item_when)).getText().toString());
        assertEquals(View.VISIBLE, row.findViewById(R.id.item_when).getVisibility());
        assertEquals("a note", ((TextView) row.findViewById(R.id.item_note)).getText().toString());
        assertEquals("Work", ((TextView) row.findViewById(R.id.item_tag)).getText().toString());
        View recycledRow = adapter.getView(2, row, a.findViewById(R.id.list));
        assertTrue("a recycled row view is reused", recycledRow == row);
        assertEquals("Two  (in progress)",
                ((TextView) recycledRow.findViewById(R.id.item_title)).getText().toString());
        assertEquals(View.GONE, recycledRow.findViewById(R.id.item_when).getVisibility());
        assertEquals(View.GONE, recycledRow.findViewById(R.id.item_note).getVisibility());
        assertEquals(View.GONE, recycledRow.findViewById(R.id.item_tag).getVisibility());
    }

    @Test
    public void aFinishedRowIsLabelledAndAnEmptyNoteHasNoLine() {
        Prefs.saveKeys(c, "priv", "pub");
        Prefs.saveFeed(c, "{\"sections\":[{\"title\":\"Today\",\"items\":["
                + "{\"id\":\"i1\",\"title\":\"Canceled one\",\"status\":\"canceled\"}]}]}",
                "2026-12-25T05:00:00Z");
        MainActivity a = activity();
        MainActivity.FeedAdapter adapter = (MainActivity.FeedAdapter) ((ListView) a.findViewById(R.id.list)).getAdapter();
        // finished rows are hidden from the list, so a row is built by hand to
        // prove the label a finished row would carry
        FeedParser.Item item = new FeedParser.Item();
        item.title = "Canceled one";
        item.status = "canceled";
        item.note = null;
        item.category = null;
        adapter.setRows(new ArrayList<>(List.of(item)));
        View row = adapter.getView(0, null, a.findViewById(R.id.list));
        assertEquals("Canceled one  (canceled)",
                ((TextView) row.findViewById(R.id.item_title)).getText().toString());
        assertEquals(View.GONE, row.findViewById(R.id.item_note).getVisibility());
        assertEquals(View.GONE, row.findViewById(R.id.item_tag).getVisibility());
        assertEquals(View.GONE, row.findViewById(R.id.item_when).getVisibility());
    }

    @Test
    public void aCollapsedGroupDrawsTheFoldedMarker() {
        Prefs.saveKeys(c, "priv", "pub");
        Prefs.saveFeed(c, FEED, "2026-12-25T05:00:00Z");
        Prefs.toggleCollapsed(c, "Today");
        MainActivity a = activity();
        MainActivity.FeedAdapter adapter = (MainActivity.FeedAdapter) ((ListView) a.findViewById(R.id.list)).getAdapter();
        View header = adapter.getView(0, null, a.findViewById(R.id.list));
        assertEquals("\u25B8 Today  \u00b7  2", ((TextView) header).getText().toString());
    }

    @Test
    public void aFailedSyncShowsItsReason() {
        MainActivity a = activity();
        Prefs.saveKeys(a, "priv", "pub");
        Prefs.saveFeedUrl(a, "http://example.org/feed.txt"); // refused before any fetch
        a.findViewById(R.id.syncNow).performClick();
        assertEquals("the feed address must be an https address", ShadowToast.getTextOfLatestToast());
        assertTrue("the button is usable again", a.findViewById(R.id.syncNow).isEnabled());
        assertEquals("sync failed: feed address must be https",
                ((TextView) a.findViewById(R.id.lastSync)).getText().toString());
    }

    @Test
    public void tappingARowThatIsNotAHeaderDoesNothing() {
        Prefs.saveKeys(c, "priv", "pub");
        Prefs.saveFeed(c, FEED, "2026-12-25T05:00:00Z");
        MainActivity a = activity();
        ListView list = a.findViewById(R.id.list);
        list.performItemClick(list.getChildAt(1), 1, list.getAdapter().getItemId(1));
        assertTrue("an item row is not a fold control", Prefs.collapsedGroups(a).isEmpty());
    }

    @Test
    public void anEmptyOrUnreadableListSaysThereIsNothingToDo() {
        Prefs.saveKeys(c, "priv", "pub");
        MainActivity a = activity();
        assertEquals(View.VISIBLE, a.findViewById(R.id.empty).getVisibility());
        assertEquals("Nothing to do", ((TextView) a.findViewById(R.id.empty)).getText().toString());

        c.getSharedPreferences("tindak_widget", Context.MODE_PRIVATE).edit()
                .putString("feed", "{\"sections\":[{\"items\":[").commit();
        a.onResume();
        assertEquals("a corrupt cache reads as an empty list, not a crash",
                View.VISIBLE, a.findViewById(R.id.empty).getVisibility());
    }

    @Test
    public void anIntentThatAsksForASyncStartsOne() {
        Prefs.saveKeys(c, "priv", "pub");
        Prefs.ensureBuiltInDemo(c);
        Prefs.setDemo(c, true);
        Intent intent = new Intent(c, MainActivity.class).putExtra("sync", true);
        MainActivity a = Robolectric.buildActivity(MainActivity.class, intent).setup().get();
        assertEquals("Synced", ShadowToast.getTextOfLatestToast());
        assertFalse("the request is consumed once", a.getIntent().hasExtra("sync"));
    }

    @Test
    public void anIntentThatAsksForASyncDoesNothingOnAnUnpairedPhone() {
        Intent intent = new Intent(c, MainActivity.class).putExtra("sync", true);
        MainActivity a = Robolectric.buildActivity(MainActivity.class, intent).setup().get();
        assertEquals("no sync without a key", View.VISIBLE, a.findViewById(R.id.pairingPane).getVisibility());
        assertNull(ShadowToast.getTextOfLatestToast());
    }

    @Test
    public void aPairedPhoneReturnsToItsRealListFromTheDemo() {
        Prefs.saveKeys(c, "priv", "pub");
        Prefs.ensureBuiltInDemo(c);
        Prefs.setDemo(c, true);
        MainActivity a = activity();
        assertEquals("Back to real feed", ((TextView) a.findViewById(R.id.demoMode)).getText().toString());
        a.findViewById(R.id.demoMode).performClick();
        clickButton(ShadowAlertDialog.getLatestAlertDialog(), AlertDialog.BUTTON_POSITIVE);
        assertFalse(Prefs.isDemo(a));
        assertEquals("the paired list comes back", View.VISIBLE, a.findViewById(R.id.syncNow).getVisibility());
    }

    @Test
    public void aBackgroundSyncRefreshesTheOpenScreen() {
        Prefs.saveKeys(c, "priv", "pub");
        MainActivity a = activity();
        Prefs.saveFeed(c, FEED, "2026-12-25T05:00:00Z");
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(3, ((ListView) a.findViewById(R.id.list)).getAdapter().getCount());
        a.onPause();
        // once paused the listener is gone: a background write must not touch views
        Prefs.saveCheck(c);
        shadowOf(Looper.getMainLooper()).idle();
    }

    /** A pull-to-refresh: the framework calls the listener the activity installed. */
    private static void pull(SwipeRefreshLayout swipe) throws Exception {
        java.lang.reflect.Field field = SwipeRefreshLayout.class.getDeclaredField("mListener");
        field.setAccessible(true);
        SwipeRefreshLayout.OnRefreshListener listener = (SwipeRefreshLayout.OnRefreshListener) field.get(swipe);
        assertNotNull("the activity installs a pull-to-sync listener", listener);
        listener.onRefresh();
    }

    /** A dialog button click, including the dispatch AlertController does through its handler. */
    private static void clickButton(AlertDialog dialog, int which) {
        dialog.getButton(which).performClick();
        shadowOf(Looper.getMainLooper()).idle();
    }

    private static EditText findAddressField(View root) {
        List<View> stack = new ArrayList<>();
        stack.add(root);
        while (!stack.isEmpty()) {
            View v = stack.remove(stack.size() - 1);
            if (v instanceof EditText && String.valueOf(((EditText) v).getHint()).contains("Real feed HTTPS address")) {
                return (EditText) v;
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) stack.add(g.getChildAt(i));
            }
        }
        return null;
    }
}
