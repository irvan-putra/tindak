package com.vanipy.tindak;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Feed addresses and feed bodies, checked before anything is fetched or parsed.
 *
 * The address may be any https address: a Files page (which wraps the payload in
 * a viewer) or a plain payload file on any host, a friend's own Pages site
 * included. http, file:// and anything without a host are refused. The preview
 * pin a Files viewer writes into the address bar is still dropped first
 * (FeedUrlSanitizeTest), so a pasted pinned address keeps working.
 */
public class FeedAddressTest {

    private static final String PAYLOAD = "IFW1." + "Ab3_-" + "xYz9Q" + "0123456789abcdefghijklmnopqrstuvwxyz";

    @Test
    public void filesPageAccepted() {
        assertTrue(SyncEngine.isAcceptedFeedAddress("https://files.instinct.com/example-feed"));
    }

    @Test
    public void plainFileOnAnyHttpsHostAccepted() {
        assertTrue(SyncEngine.isAcceptedFeedAddress("https://vanipy.com/tindak/feed/index.txt"));
        assertTrue(SyncEngine.isAcceptedFeedAddress("https://friend.github.io/tindak-feed/feed.txt"));
        assertTrue(SyncEngine.isAcceptedFeedAddress("https://example.net/a/b/c"));
    }

    @Test
    public void surroundingSpaceTolerated() {
        assertTrue(SyncEngine.isAcceptedFeedAddress("  https://friend.github.io/feed.txt \n"));
    }

    @Test
    public void previewPinDroppedThenAccepted() {
        assertTrue(SyncEngine.isAcceptedFeedAddress(
                "https://files.instinct.com/example-feed?preview=filerevision-test-dummy"));
    }

    @Test
    public void plainHttpRefused() {
        assertFalse(SyncEngine.isAcceptedFeedAddress("http://files.instinct.com/example-feed"));
        assertFalse(SyncEngine.isAcceptedFeedAddress("http://friend.github.io/feed.txt"));
    }

    @Test
    public void otherSchemesRefused() {
        assertFalse(SyncEngine.isAcceptedFeedAddress("file:///sdcard/feed.txt"));
        assertFalse(SyncEngine.isAcceptedFeedAddress("ftp://example.com/feed.txt"));
        assertFalse(SyncEngine.isAcceptedFeedAddress("feed.txt"));
    }

    @Test
    public void addressWithoutHostRefused() {
        assertFalse(SyncEngine.isAcceptedFeedAddress(""));
        assertFalse(SyncEngine.isAcceptedFeedAddress("   "));
        assertFalse(SyncEngine.isAcceptedFeedAddress(null));
        assertFalse(SyncEngine.isAcceptedFeedAddress("https://"));
    }

    @Test
    public void filesHostIsTheOnlyViewerShape() {
        assertFalse(SyncEngine.isStaticFeed("https://files.instinct.com/example-feed"));
        assertTrue(SyncEngine.isStaticFeed("https://vanipy.com/tindak/feed/index.txt"));
        assertTrue(SyncEngine.isStaticFeed("https://friend.github.io/feed.txt"));
        assertFalse(SyncEngine.isStaticFeed(null));
    }

    @Test
    public void bodyWithPayloadYieldsIt() {
        assertEquals(PAYLOAD.substring(5), SyncEngine.payloadIn("<pre>" + PAYLOAD + "</pre>"));
    }

    @Test
    public void bodyWithoutPayloadRefused() {
        assertNull(SyncEngine.payloadIn("<html><body>nothing here</body></html>"));
        assertNull(SyncEngine.payloadIn("IFW1.short"));
        assertNull(SyncEngine.payloadIn(""));
    }

    @Test
    public void awaitingMarkerIsItsOwnState() {
        assertEquals("AWAITING", SyncEngine.payloadIn("IFW0.awaiting-pairing"));
        assertEquals("AWAITING", SyncEngine.payloadIn("<p>IFW0.awaiting-pairing</p>"));
    }
}
