package com.vanipy.tindak;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/**
 * The rows a launcher draws below API 31, where the collection is filled by the
 * RemoteViewsService instead of a bound snapshot.
 *
 * The widget stays a flat list of active items: finished rows are hidden here
 * too, and a row is dropped rather than drawn stale once the feed mode has
 * changed under it.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30)
public class WidgetServiceTest {
    private static final String FEED = "{\"sections\":[{\"title\":\"Today\",\"items\":["
            + "{\"id\":\"i1\",\"title\":\"One\",\"note\":\"a note\",\"status\":\"in_progress\","
            + "\"when\":\"2026-12-26\",\"category\":\"Work\"},"
            + "{\"id\":\"i2\",\"title\":\"Two\",\"status\":\"done\"},"
            + "{\"id\":\"i3\",\"title\":\"Three\"}]}]}";
    private Context c;
    private AppWidgetManager awm;

    @Before
    public void setUp() {
        c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("tindak_widget", Context.MODE_PRIVATE).edit().clear().commit();
        awm = AppWidgetManager.getInstance(c);
    }

    private int bind(int id, int heightDp) {
        shadowOf(awm).bindAppWidgetId(id, new ComponentName(c, WidgetProvider.class));
        Bundle options = new Bundle();
        options.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, heightDp);
        awm.updateAppWidgetOptions(id, options);
        return id;
    }

    @Test
    public void theFactoryIsBuiltFromTheWidgetTheLauncherAsks() {
        WidgetService service = Robolectric.buildService(WidgetService.class).create().get();
        int id = bind(701, 48);
        Intent intent = new Intent(c, WidgetService.class)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
        WidgetService.Factory factory = (WidgetService.Factory) service.onGetViewFactory(intent);
        assertNotNull(factory);
        assertTrue("a 48dp cell is the compact shape", factory.compact());
        // no widget id at all: the service still answers, as the wide shape
        assertFalse(((WidgetService.Factory) service.onGetViewFactory(new Intent(c, WidgetService.class))).compact());
    }

    @Test
    public void rowsAreActiveItemsOnlyAndInFeedOrder() {
        Prefs.saveFeed(c, FEED, "2026-12-25T05:00:00Z");
        WidgetService.Factory f = new WidgetService.Factory(c, bind(702, 48));
        f.onCreate();
        assertEquals(2, f.getCount());
        assertEquals(2, f.getViewTypeCount());
        assertTrue(f.hasStableIds());
        assertEquals(1, f.getItemId(1));
        assertNull("a plain list draws no loading view", f.getLoadingView());
        assertEquals("One  (in progress)", ((TextView) f.getViewAt(0)
                .apply(c, new FrameLayout(c)).findViewById(R.id.item_title)).getText().toString());
    }

    @Test
    public void aCompactRowKeepsTheDateNoteAndTagItHas() {
        Prefs.saveFeed(c, FEED, "2026-12-25T05:00:00Z");
        WidgetService.Factory f = new WidgetService.Factory(c, bind(703, 48));
        f.onDataSetChanged();
        View row = f.getViewAt(0).apply(c, new FrameLayout(c));
        assertEquals("Sat Dec 26", ((TextView) row.findViewById(R.id.item_when)).getText().toString());
        assertEquals(View.VISIBLE, row.findViewById(R.id.item_when).getVisibility());
        assertEquals("a note", ((TextView) row.findViewById(R.id.item_note)).getText().toString());
        assertEquals(View.VISIBLE, row.findViewById(R.id.item_note).getVisibility());
        assertEquals("Work", ((TextView) row.findViewById(R.id.item_tag)).getText().toString());
        assertEquals(View.VISIBLE, row.findViewById(R.id.item_tag).getVisibility());
    }

    @Test
    public void aRowWithoutDateNoteOrTagHidesThoseLines() {
        Prefs.saveFeed(c, FEED, "2026-12-25T05:00:00Z");
        WidgetService.Factory f = new WidgetService.Factory(c, bind(704, 48));
        f.onDataSetChanged();
        View row = f.getViewAt(1).apply(c, new FrameLayout(c));
        assertEquals("Three", ((TextView) row.findViewById(R.id.item_title)).getText().toString());
        assertEquals(View.GONE, row.findViewById(R.id.item_when).getVisibility());
        assertEquals(View.GONE, row.findViewById(R.id.item_note).getVisibility());
        assertEquals(View.GONE, row.findViewById(R.id.item_tag).getVisibility());
    }

    @Test
    public void demoRowsAreLabelledAndTheExpandedShapeHasItsOwnLayout() {
        Prefs.ensureBuiltInDemo(c);
        Prefs.setDemo(c, true);
        WidgetService.Factory f = new WidgetService.Factory(c, bind(705, 180));
        f.onDataSetChanged();
        assertFalse(f.compact());
        View row = f.getViewAt(0).apply(c, new FrameLayout(c));
        assertTrue(((TextView) row.findViewById(R.id.item_title)).getText().toString().startsWith("DEMO: "));
    }

    @Test
    public void anItemBuiltForAnotherLauncherNeedsNoWidgetId() {
        FeedParser.Item item = new FeedParser.Item();
        item.title = "Fictional row";
        item.status = "in_progress";
        View row = WidgetService.itemView(c, item, false).apply(c, new FrameLayout(c));
        assertEquals("Fictional row  (in progress)",
                ((TextView) row.findViewById(R.id.item_title)).getText().toString());
        assertNotNull("every line of the row opens the app", row.findViewById(R.id.item_row));
    }

    @Test
    public void noCachedListMeansNoRows() {
        WidgetService.Factory f = new WidgetService.Factory(c, bind(706, 48));
        f.onDataSetChanged();
        assertEquals(0, f.getCount());
    }

    @Test
    public void aCorruptCachedListMeansNoRowsNotACrash() {
        c.getSharedPreferences("tindak_widget", Context.MODE_PRIVATE).edit()
                .putString("feed", "{\"sections\":[{\"items\":[").commit();
        WidgetService.Factory f = new WidgetService.Factory(c, bind(707, 48));
        f.onDataSetChanged();
        assertEquals(0, f.getCount());
    }

    @Test
    public void aRowOutsideTheListIsRefused() {
        Prefs.saveFeed(c, FEED, "2026-12-25T05:00:00Z");
        WidgetService.Factory f = new WidgetService.Factory(c, bind(708, 48));
        f.onDataSetChanged();
        assertNull(f.getViewAt(-1));
        assertNull(f.getViewAt(2));
    }

    @Test
    public void aModeSwitchDropsRowsBuiltForTheOldList() {
        Prefs.saveFeed(c, FEED, "2026-12-25T05:00:00Z");
        WidgetService.Factory f = new WidgetService.Factory(c, bind(709, 48));
        f.onDataSetChanged();
        assertEquals(2, f.getCount());
        Prefs.saveFeedUrl(c, "https://example.org/feed.txt"); // bumps the mode epoch
        assertEquals("rows from the other mode are not drawn", 0, f.getCount());
        assertNull(f.getViewAt(0));
        f.onDestroy();
    }

    @Test
    public void aRowWithNoNoteOrTagHidesBothLines() {
        FeedParser.Item item = new FeedParser.Item();
        item.title = "Bare row";
        item.note = null;
        item.category = null;
        View row = WidgetService.itemView(c, item, true).apply(c, new FrameLayout(c));
        assertEquals(View.GONE, row.findViewById(R.id.item_note).getVisibility());
        assertEquals(View.GONE, row.findViewById(R.id.item_tag).getVisibility());
    }
}
