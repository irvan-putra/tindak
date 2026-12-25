package com.vanipy.tindak;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import androidx.work.testing.WorkManagerTestInitHelper;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/**
 * What the launcher is handed for one widget cell.
 *
 * A one-column cell gets a counter, because there is no room for a row; two
 * columns and wider get the real list. Both shapes are built here from the
 * cached feed, so the launcher never has to ask the app for anything.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 32)
public class WidgetProviderTest {
    private static final String FEED = "{\"generated_at\":\"2026-12-25T05:00:00Z\",\"sections\":["
            + "{\"id\":\"s1\",\"title\":\"Today\",\"items\":["
            + "{\"id\":\"i1\",\"title\":\"One\",\"status\":\"open\"},"
            + "{\"id\":\"i2\",\"title\":\"Two\",\"status\":\"open\"}]}]}";
    private Context c;
    private AppWidgetManager awm;
    private WidgetProvider provider;

    @Before
    public void setUp() {
        c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("tindak_widget", Context.MODE_PRIVATE).edit().clear().commit();
        WorkManagerTestInitHelper.initializeTestWorkManager(c);
        awm = AppWidgetManager.getInstance(c);
        provider = new WidgetProvider();
    }

    private int bind(int id, int widthDp, int heightDp) {
        shadowOf(awm).bindAppWidgetId(id, new ComponentName(c, WidgetProvider.class));
        Bundle options = new Bundle();
        options.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, widthDp);
        options.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, heightDp);
        awm.updateAppWidgetOptions(id, options);
        return id;
    }

    @Test
    public void aOneColumnCellShowsHowManyItemsAreWaiting() {
        Prefs.saveFeed(c, FEED, "2026-12-25T05:00:00Z");
        int id = bind(501, 72, 96);
        provider.onUpdate(c, awm, new int[]{id});
        View cell = shadowOf(awm).getViewFor(id);
        assertNotNull(cell);
        TextView count = cell.findViewById(R.id.widget_summary_count);
        assertEquals("2", count.getText().toString());
        assertEquals("tindak: 2 items. Tap for full list.",
                cell.findViewById(R.id.widget_summary_root).getContentDescription());
    }

    @Test
    public void aDemoCounterSaysDemoAndStopsAtThreeDigits() {
        Prefs.ensureBuiltInDemo(c);
        Prefs.setDemo(c, true);
        assertTrue(Prefs.isDemo(c));
        int id = bind(502, 72, 96);
        WidgetProvider.updateOne(c, awm, id);
        assertEquals("D 6", ((TextView) shadowOf(awm).getViewFor(id)
                .findViewById(R.id.widget_summary_count)).getText().toString());

        StringBuilder many = new StringBuilder("{\"sections\":[{\"title\":\"DEMO - Many\",\"items\":[");
        for (int i = 0; i < 1000; i++) {
            if (i > 0) many.append(',');
            many.append("{\"id\":\"demo-").append(i).append("\"}");
        }
        many.append("]}]}");
        Prefs.saveFeed(c, many.toString(), "");
        WidgetProvider.updateOne(c, awm, id);
        assertEquals("a counter that would not fit reads 999+", "D 999+",
                ((TextView) shadowOf(awm).getViewFor(id).findViewById(R.id.widget_summary_count)).getText().toString());
    }

    @Test
    public void anEmptyPhoneStillDrawsItsEmptyState() {
        int id = bind(503, 200, 180);
        WidgetProvider.updateOne(c, awm, id);
        View cell = shadowOf(awm).getViewFor(id);
        assertEquals(View.VISIBLE, cell.findViewById(R.id.widget_empty).getVisibility());
        assertEquals("No items synced yet", ((TextView) cell.findViewById(R.id.widget_empty)).getText().toString());
    }

    @Test
    public void aSyncedListHidesTheEmptyState() {
        Prefs.saveFeed(c, FEED, "2026-12-25T05:00:00Z");
        int id = bind(504, 200, 180);
        WidgetProvider.updateOne(c, awm, id);
        assertEquals(View.GONE, shadowOf(awm).getViewFor(id).findViewById(R.id.widget_empty).getVisibility());
    }

    @Test
    public void demoModeSaysTheListIsDemoNotEmpty() {
        Prefs.ensureBuiltInDemo(c);
        Prefs.setDemo(c, true);
        assertTrue(Prefs.isDemo(c));
        int id = bind(505, 200, 180);
        WidgetProvider.updateOne(c, awm, id);
        assertEquals("DEMO - no synthetic items synced", ((TextView) shadowOf(awm).getViewFor(id)
                .findViewById(R.id.widget_empty)).getText().toString());
    }

    @Test
    public void aCorruptCachedListStillDrawsTheWidget() {
        // A half-written cache must leave a usable widget, not a blank cell.
        c.getSharedPreferences("tindak_widget", Context.MODE_PRIVATE).edit()
                .putString("feed", "{\"sections\":[{\"items\":[").commit();
        int id = bind(506, 200, 180);
        WidgetProvider.updateOne(c, awm, id);
        assertNotNull(shadowOf(awm).getViewFor(id).findViewById(R.id.widget_list));
    }

    @Test
    public void aResizeRewritesTheCellAndRefreshesItsRows() {
        Prefs.saveFeed(c, FEED, "2026-12-25T05:00:00Z");
        int id = bind(507, 72, 96);
        provider.onAppWidgetOptionsChanged(c, awm, id, new Bundle());
        assertEquals("2", ((TextView) shadowOf(awm).getViewFor(id)
                .findViewById(R.id.widget_summary_count)).getText().toString());
        bind(507, 200, 180);
        provider.onAppWidgetOptionsChanged(c, awm, id, new Bundle());
        assertNotNull(shadowOf(awm).getViewFor(id).findViewById(R.id.widget_list));
    }

    @Test
    public void aBackgroundSyncRefreshesEveryBoundCell() {
        Prefs.saveFeed(c, FEED, "2026-12-25T05:00:00Z");
        int small = bind(508, 72, 96);
        int wide = bind(509, 200, 180);
        WidgetProvider.refreshAll(c);
        assertEquals("2", ((TextView) shadowOf(awm).getViewFor(small)
                .findViewById(R.id.widget_summary_count)).getText().toString());
        assertEquals(View.GONE, shadowOf(awm).getViewFor(wide).findViewById(R.id.widget_empty).getVisibility());
        WidgetProvider.updateAll(c);
        assertNotNull(shadowOf(awm).getViewFor(wide).findViewById(R.id.widget_list));
    }

    @Test
    public void nothingBoundMeansNothingToRefresh() {
        // The common case on a phone with no widget placed: a sync must not
        // throw just because there is nothing on the home screen.
        assertEquals(0, awm.getAppWidgetIds(new ComponentName(c, WidgetProvider.class)).length);
        WidgetProvider.refreshAll(c);
    }

    @Test
    public void aModeSwitchBlanksEveryCellBeforeTheListChanges() {
        Prefs.saveFeed(c, FEED, "2026-12-25T05:00:00Z");
        int small = bind(510, 72, 96);
        int wide = bind(511, 200, 180);
        WidgetProvider.blankAll(c);
        assertEquals("...", ((TextView) shadowOf(awm).getViewFor(small)
                .findViewById(R.id.widget_summary_count)).getText().toString());
        assertEquals("...", ((TextView) shadowOf(awm).getViewFor(wide)
                .findViewById(R.id.widget_summary_count)).getText().toString());
    }

    @Test
    @Config(sdk = 30)
    public void anOlderLauncherGetsAListAdapterInsteadOfASnapshot() {
        // Below API 31 the collection is filled by the RemoteViewsService, so
        // the widget hands over an intent that carries its own size and epoch.
        Prefs.saveFeed(c, FEED, "2026-12-25T05:00:00Z");
        int id = bind(512, 200, 180);
        WidgetProvider.updateOne(c, awm, id);
        assertNotNull(shadowOf(awm).getViewFor(id).findViewById(R.id.widget_list));
    }

    @Test
    @Config(sdk = 30)
    public void anOlderCompactLauncherAlsoGetsTheListPath() {
        Prefs.saveFeed(c, FEED, "2026-12-25T05:00:00Z");
        int id = bind(513, 200, 96);
        WidgetProvider.updateOne(c, awm, id);
        assertNotNull(shadowOf(awm).getViewFor(id).findViewById(R.id.widget_list));
    }

    @Test
    public void theBoundRowSnapshotIsBuiltFromTheCachedFeed() {
        // What the API 31+ path hands the launcher: one immutable snapshot of
        // the rows, built here rather than by a service the launcher calls.
        Prefs.saveFeed(c, FEED, "2026-12-25T05:00:00Z");
        FeedParser.Feed feed;
        try {
            feed = FeedParser.parse(FEED);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        android.widget.RemoteViews.RemoteCollectionItems.Builder builder =
                new android.widget.RemoteViews.RemoteCollectionItems.Builder().setHasStableIds(true).setViewTypeCount(2);
        long row = 0;
        for (FeedParser.Section section : feed.sections) {
            for (FeedParser.Item item : section.items) {
                builder.addItem(row++, WidgetService.itemView(c, item, true));
            }
        }
        assertNotNull(builder.build());
        assertEquals(2, row);
    }

    @Test
    public void aWideButShortCellStillGetsTheListInItsCompactShape() {
        Prefs.saveFeed(c, FEED, "2026-12-25T05:00:00Z");
        int id = bind(514, 200, 96); // wide enough for rows, short enough to stay compact
        WidgetProvider.updateOne(c, awm, id);
        assertNotNull(shadowOf(awm).getViewFor(id).findViewById(R.id.widget_list));
    }

    @Test
    public void theCounterAndPaddingFollowTheCellSize() {
        assertTrue(WidgetProvider.summaryForSize(48, 48));
        assertEquals(4, WidgetProvider.paddingDpForHeight(48));
        assertEquals(10, WidgetProvider.paddingDpForHeight(180));
        assertEquals(0, WidgetProvider.itemCount(null));
        assertEquals(2, WidgetProvider.itemCount(FEED));
    }
}
