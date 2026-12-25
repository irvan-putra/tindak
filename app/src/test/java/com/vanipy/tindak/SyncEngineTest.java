package com.vanipy.tindak;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowWebView;

/**
 * The sync, end to end without a phone: the page flow a WebView drives, the
 * byte fetch behind it, and the decision that turns a payload into a replaced
 * list, an "already up to date" or a reported failure.
 *
 * The fetch talks to a real HTTP server on the loopback address, so redirects,
 * ETag/304 reuse, cookies, error streams, the 4 MiB cap and the progress
 * coalescing are met as the phone meets them rather than as a stub pretends.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 32, shadows = {SyncEngineTest.RecordingWebView.class})
public class SyncEngineTest {
    /** Records the WebView that run() builds, so the page callbacks can be driven. */
    @Implements(WebView.class)
    public static class RecordingWebView extends ShadowWebView {
        static WebView last;
        public RecordingWebView() {}
        @Implementation
        protected void loadUrl(String url) {
            last = (WebView) realView;
            super.loadUrl(url);
        }
    }

    private static final String PAYLOAD = "IFW1.Ab3_-xYz9Q0123456789abcdefghijklmnopqrstuvwxyz";
    private static final String AWAITING = "IFW0.awaiting-pairing";
    /** The payload as the app keeps it: the body carries the IFW1. marker, the payload does not. */
    private static final String BARE_PAYLOAD = PAYLOAD.substring("IFW1.".length());

    private Context c;
    private FakeFeedServer server;
    private String base;
    private final Properties fixture = new Properties();
    private volatile FakeFeedServer.Handler handler;

    @Before
    public void startServer() throws Exception {
        c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("tindak_widget", Context.MODE_PRIVATE).edit().clear().commit();
        try (InputStream in = SyncEngineTest.class.getResourceAsStream("/feed-decrypt-fixture.properties")) {
            fixture.load(new java.io.InputStreamReader(in, StandardCharsets.UTF_8));
        }
        handler = request -> FakeFeedServer.reply(200, "text/plain", PAYLOAD, Collections.emptyMap());
        server = new FakeFeedServer();
        server.handle(request -> handler.handle(request));
        base = server.base();
    }

    @After
    public void stopServer() throws IOException {
        server.close();
    }

    // ---------------------------------------------------------------- fetch

    @Test
    public void aPlainPayloadIsHandedToThePageAndRememberedForANextTime() throws Exception {
        String etag = "\"v1\"";
        handler = request -> FakeFeedServer.reply(200, "text/plain; charset=utf-8",
                PAYLOAD.getBytes(StandardCharsets.UTF_8), Map.of("ETag", etag));
        String[] found = {null};
        WebResourceResponse res = SyncEngine.fetch(c, base + "/feed.txt", "127.0.0.1",
                CookieManager.getInstance(), found, mainHandler(), null, new boolean[]{false});
        assertNotNull(res);
        assertEquals(200, res.getStatusCode());
        assertEquals("OK", res.getReasonPhrase());
        assertEquals("text/plain", res.getMimeType());
        assertEquals(PAYLOAD, readAll(res.getData()));
        assertEquals(BARE_PAYLOAD, found[0]);
        // the host's own validator and the bytes are kept together, which is
        // what lets the next sync be answered with a 304
        assertEquals(etag, FetchCache.etag(c, base + "/feed.txt"));
        assertEquals(BARE_PAYLOAD, FetchCache.payload(c, base + "/feed.txt"));
        assertEquals(PAYLOAD, new String(FetchCache.body(c, base + "/feed.txt"), StandardCharsets.UTF_8));
    }

    @Test
    public void aPageWithNoPayloadIsPassedThroughButNotRemembered() throws Exception {
        handler = request -> FakeFeedServer.reply(200, "text/html", "<html>nothing here</html>",
                Map.of("ETag", "\"v1\""));
        String[] found = {null};
        WebResourceResponse res = SyncEngine.fetch(c, base + "/page", "127.0.0.1",
                CookieManager.getInstance(), found, null, null, new boolean[]{false});
        assertNull(found[0]);
        assertEquals("<html>nothing here</html>", readAll(res.getData()));
        assertNull(FetchCache.body(c, base + "/page"));
    }

    @Test
    public void theAwaitingMarkerIsAStateAndIsNotCached() throws Exception {
        handler = request -> FakeFeedServer.reply(200, "text/plain", AWAITING, Map.of("ETag", "\"v1\""));
        String[] found = {null};
        SyncEngine.fetch(c, base + "/feed.txt", "127.0.0.1", CookieManager.getInstance(), found,
                mainHandler(), null, new boolean[]{false});
        assertEquals("AWAITING", found[0]);
        assertNull("nothing published yet is not a list to reuse", FetchCache.payload(c, base + "/feed.txt"));
    }

    @Test
    public void aPayloadAlreadyFoundIsNotOverwrittenByASecondResource() throws Exception {
        handler = request -> FakeFeedServer.reply(200, "text/plain", PAYLOAD, Map.of("ETag", "\"v1\""));
        String[] found = {"IFW1.AlreadyFoundEarlierInThisSync0000000000"};
        WebResourceResponse res = SyncEngine.fetch(c, base + "/feed.txt", "127.0.0.1",
                CookieManager.getInstance(), found, null, null, new boolean[]{false});
        assertEquals("IFW1.AlreadyFoundEarlierInThisSync0000000000", found[0]);
        assertNull("the later resource does not replace the cache entry", FetchCache.payload(c, base + "/feed.txt"));
        assertEquals(200, res.getStatusCode());
    }

    @Test
    public void anUnchangedFeedIsAnsweredFromTheCacheWithoutDownloadingItAgain() throws Exception {
        String url = base + "/feed.txt";
        FetchCache.save(c, url, "\"v1\"", PAYLOAD.getBytes(StandardCharsets.UTF_8), BARE_PAYLOAD);
        assertNotNull("the cache is what a 304 reuses", FetchCache.body(c, url));
        assertNotNull(FetchCache.payload(c, url));
        handler = request -> "\"v1\"".equals(request.header("If-None-Match"))
                ? FakeFeedServer.reply(304, "text/plain; charset=utf-8", (String) null, Collections.emptyMap())
                : FakeFeedServer.reply(200, "text/plain", "should not be downloaded", Collections.emptyMap());
        String[] found = {null};
        WebResourceResponse res = SyncEngine.fetch(c, url, "127.0.0.1", CookieManager.getInstance(), found,
                mainHandler(), null, new boolean[]{false});
        assertEquals("\"v1\"", server.ifNoneMatch().get(server.ifNoneMatch().size() - 1));
        assertEquals(200, res.getStatusCode());
        assertEquals("text/plain", res.getMimeType());
        assertEquals(PAYLOAD, readAll(res.getData()));
        assertEquals(BARE_PAYLOAD, found[0]);
    }

    @Test
    public void anUnchangedFeedWithNoContentTypeStillReusesTheCachedBytes() throws Exception {
        String url = base + "/feed.txt";
        FetchCache.save(c, url, "\"v1\"", PAYLOAD.getBytes(StandardCharsets.UTF_8), PAYLOAD);
        handler = request -> FakeFeedServer.reply(304, null, (String) null, Collections.emptyMap());
        String[] found = {null};
        WebResourceResponse res = SyncEngine.fetch(c, url, "127.0.0.1", CookieManager.getInstance(), found,
                null, null, new boolean[]{false});
        assertEquals("application/octet-stream", res.getMimeType());
        assertEquals(PAYLOAD, readAll(res.getData()));
    }

    @Test
    public void anUnchangedFeedWithNothingCachedFallsBackToThePage() throws Exception {
        handler = request -> FakeFeedServer.reply(304, "text/plain", (String) null, Collections.emptyMap());
        assertNull(SyncEngine.fetch(c, base + "/feed.txt", "127.0.0.1", CookieManager.getInstance(),
                new String[]{null}, null, null, new boolean[]{false}));
    }

    @Test
    public void anUnchangedFeedWithOnlyHalfACacheFallsBackToThePage() throws Exception {
        String url = base + "/feed.txt";
        FetchCache.save(c, url, "\"v1\"", PAYLOAD.getBytes(StandardCharsets.UTF_8), PAYLOAD);
        // the body survived but the payload did not: a 304 could not serve a list
        assertTrue(new java.io.File(FetchCache.dir(c), FetchCache.key(url) + ".payload").delete());
        handler = request -> FakeFeedServer.reply(304, "text/plain", (String) null, Collections.emptyMap());
        assertNull(SyncEngine.fetch(c, url, "127.0.0.1", CookieManager.getInstance(),
                new String[]{null}, null, null, new boolean[]{false}));
    }

    @Test
    public void aRedirectOnTheSameHostIsFollowed() throws Exception {
        handler = request -> "/feed.txt".equals(request.path)
                ? FakeFeedServer.reply(302, null, (String) null, Map.of("Location", "/moved/feed.txt"))
                : FakeFeedServer.reply(200, "text/plain", PAYLOAD, Collections.emptyMap());
        String[] found = {null};
        WebResourceResponse res = SyncEngine.fetch(c, base + "/feed.txt", "127.0.0.1",
                CookieManager.getInstance(), found, null, null, new boolean[]{false});
        assertEquals(BARE_PAYLOAD, found[0]);
        assertEquals(200, res.getStatusCode());
    }

    @Test
    public void aRedirectWithNoDestinationIsRefused() throws Exception {
        handler = request -> FakeFeedServer.reply(302, null, (String) null, Collections.emptyMap());
        assertNull(SyncEngine.fetch(c, base + "/feed.txt", "127.0.0.1", CookieManager.getInstance(),
                new String[]{null}, null, null, new boolean[]{false}));
    }

    @Test
    public void aRedirectOffTheFeedHostIsRefused() throws Exception {
        handler = request -> FakeFeedServer.reply(302, null, (String) null,
                Map.of("Location", "https://elsewhere.example/feed.txt"));
        assertNull("a feed cannot bounce the phone to another origin",
                SyncEngine.fetch(c, base + "/feed.txt", "127.0.0.1", CookieManager.getInstance(),
                        new String[]{null}, null, null, new boolean[]{false}));
    }

    @Test
    public void aRedirectLoopIsRefusedAfterFourHops() throws Exception {
        handler = request -> FakeFeedServer.reply(302, "text/plain", "moved", Map.of("Location", "/again"));
        assertNull("a feed that never arrives is not a feed",
                SyncEngine.fetch(c, base + "/feed.txt", "127.0.0.1", CookieManager.getInstance(),
                        new String[]{null}, null, null, new boolean[]{false}));
        assertEquals(4, server.requests().size());
    }

    @Test
    public void anErrorPageIsPassedThroughSoTheSyncCanSayWhatHappened() throws Exception {
        handler = request -> FakeFeedServer.reply(404, "text/plain", "no such feed", Collections.emptyMap());
        String[] found = {null};
        WebResourceResponse res = SyncEngine.fetch(c, base + "/feed.txt", "127.0.0.1",
                CookieManager.getInstance(), found, null, null, new boolean[]{false});
        assertEquals(404, res.getStatusCode());
        assertEquals("ERR", res.getReasonPhrase());
        assertEquals("no such feed", readAll(res.getData()));
        assertNull(found[0]);
    }

    @Test
    public void anErrorWithNoBodyIsRefused() throws Exception {
        handler = request -> FakeFeedServer.reply(500, null, (String) null, Collections.emptyMap());
        assertNull(SyncEngine.fetch(c, base + "/feed.txt", "127.0.0.1", CookieManager.getInstance(),
                new String[]{null}, null, null, new boolean[]{false}));
    }

    @Test
    public void aBodyOverTheCapIsRefused() throws Exception {
        byte[] big = new byte[4 * 1024 * 1024 + 1];
        java.util.Arrays.fill(big, (byte) 'a');
        handler = request -> FakeFeedServer.reply(200, "text/plain", big, Collections.emptyMap());
        assertNull("a response over the cap is not a feed",
                SyncEngine.fetch(c, base + "/feed.txt", "127.0.0.1", CookieManager.getInstance(),
                        new String[]{null}, null, null, new boolean[]{false}));
    }

    @Test
    public void aResponseWithNoContentTypeIsLabelledOctetStream() throws Exception {
        handler = request -> FakeFeedServer.reply(200, null, PAYLOAD, Collections.emptyMap());
        WebResourceResponse res = SyncEngine.fetch(c, base + "/feed.txt", "127.0.0.1",
                CookieManager.getInstance(), new String[]{null}, null, null, new boolean[]{false});
        assertEquals("application/octet-stream", res.getMimeType());
    }

    @Test
    public void cookiesAreSentBackAndTheHostsCookiesAreKept() throws Exception {
        String url = base + "/feed.txt";
        handler = request -> FakeFeedServer.reply(200, "text/plain", PAYLOAD,
                Map.of("Set-Cookie", "lease=abc; Path=/"));
        CookieManager cm = CookieManager.getInstance();
        cm.setCookie(url, "session=xyz");
        SyncEngine.fetch(c, url, "127.0.0.1", cm, new String[]{null}, null, null, new boolean[]{false});
        assertEquals("the phone sends what it holds", "session=xyz", server.cookies().get(0));
        assertTrue("the host's cookie is kept for the next request", cm.getCookie(url).contains("lease=abc"));
    }

    @Test
    public void progressCarriesTheRealByteCountAndTheDeclaredLength() throws Exception {
        byte[] body = new byte[64 * 1024];
        java.util.Arrays.fill(body, (byte) 'b');
        handler = request -> FakeFeedServer.reply(200, "text/plain", body, Collections.emptyMap());
        List<String> events = new CopyOnWriteArrayList<>();
        SyncEngine.Callback cb = new SyncEngine.Callback() {
            @Override public void onDone(boolean ok, String message) { }
            @Override public void onProgress(String stage, long done, long total) {
                events.add(stage + " " + done + "/" + total);
            }
        };
        SyncEngine.fetch(c, base + "/feed.txt", "127.0.0.1", CookieManager.getInstance(),
                new String[]{null}, mainHandler(), cb, new boolean[]{false});
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue(events.toString(), events.size() >= 1);
        assertEquals("data " + body.length + "/" + body.length, events.get(events.size() - 1));
    }

    @Test
    public void progressWithNoDeclaredLengthReportsMinusOneRatherThanAPercentage() throws Exception {
        handler = request -> FakeFeedServer.chunked(200, "text/plain", PAYLOAD.getBytes(StandardCharsets.UTF_8));
        List<String> events = new CopyOnWriteArrayList<>();
        SyncEngine.Callback cb = new SyncEngine.Callback() {
            @Override public void onDone(boolean ok, String message) { }
            @Override public void onProgress(String stage, long done, long total) {
                events.add(stage + " " + done + "/" + total);
            }
        };
        SyncEngine.fetch(c, base + "/feed.txt", "127.0.0.1", CookieManager.getInstance(),
                new String[]{null}, mainHandler(), cb, new boolean[]{false});
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue(events.toString(), events.get(events.size() - 1).endsWith("/-1"));
    }

    @Test
    public void progressStopsOnceTheSyncHasFinished() throws Exception {
        byte[] body = new byte[32 * 1024];
        handler = request -> FakeFeedServer.reply(200, "text/plain", body, Collections.emptyMap());
        List<String> events = new CopyOnWriteArrayList<>();
        SyncEngine.Callback cb = new SyncEngine.Callback() {
            @Override public void onDone(boolean ok, String message) { }
            @Override public void onProgress(String stage, long done, long total) {
                events.add(stage);
            }
        };
        SyncEngine.fetch(c, base + "/feed.txt", "127.0.0.1", CookieManager.getInstance(),
                new String[]{null}, mainHandler(), cb, new boolean[]{true});
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue("a late byte count must not overwrite the terminal state", events.isEmpty());
    }

    @Test
    public void aSubresourceThatCannotBeReadFallsBackToTheWebView() {
        assertNull("a refused connection is not a reason to fail the sync",
                SyncEngine.fetchOrLetTheWebView("https://127.0.0.1:1/x", c, "127.0.0.1",
                        CookieManager.getInstance(), new String[]{null}, null, null, new boolean[]{false}));
    }

    @Test
    public void aSubresourceThatCanBeReadIsHandedToThePage() throws Exception {
        handler = request -> FakeFeedServer.reply(200, "text/plain", PAYLOAD, Collections.emptyMap());
        String[] found = {null};
        WebResourceResponse res = SyncEngine.fetchOrLetTheWebView(base + "/feed.txt", c, "127.0.0.1",
                CookieManager.getInstance(), found, null, null, new boolean[]{false});
        assertNotNull(res);
        assertEquals(BARE_PAYLOAD, found[0]);
    }

    @Test
    public void theFeedHostAndTheFilesOriginsAreTheOnlyOnesTrusted() {
        assertTrue(SyncEngine.expectedHost("files.example.test", "files.example.test"));
        assertTrue(SyncEngine.expectedHost("files.example.test", "FILES.EXAMPLE.TEST"));
        assertTrue(SyncEngine.expectedHost("files.example.test", "files.instinct.com"));
        assertTrue(SyncEngine.expectedHost("files.example.test", "api.instinct.com"));
        assertTrue(SyncEngine.expectedHost("files.example.test", "cdn.instinctusercontent.com"));
        assertTrue(!SyncEngine.expectedHost("files.example.test", null));
        assertTrue(!SyncEngine.expectedHost("files.example.test", "tracker.example.net"));
    }

    // ----------------------------------------------------------------- run()

    @Test
    public void theBundledDemoNeedsNoNetwork() {
        Prefs.ensureBuiltInDemo(c);
        Prefs.setDemo(c, true);
        List<String> done = new CopyOnWriteArrayList<>();
        SyncEngine.run(c, (ok, message) -> done.add(ok + " " + message));
        assertEquals(List.of("true Built-in demo, offline"), done);
    }

    @Test
    public void aDemoWithoutTheBundledListStillFetchesItsOwnFeed() {
        // An older install in demo mode points at its own demo feed instead of
        // the bundled one, so the sync must still go out.
        Prefs.saveKeys(c, "priv", "pub");
        c.getSharedPreferences("tindak_widget", Context.MODE_PRIVATE).edit()
                .putBoolean("demo_mode", true).commit();
        Prefs.saveFeedUrl(c, "https://127.0.0.1:1/feed.txt");
        List<String> done = new CopyOnWriteArrayList<>();
        SyncEngine.run(c, (ok, message) -> done.add(ok + " " + message));
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(91));
        assertEquals(List.of("false timed out"), done);
    }

    @Test
    public void anotherAddressOnTheSameHostIsLeftToTheWebView() {
        Prefs.saveKeys(c, "priv", "pub");
        Prefs.saveFeedUrl(c, "https://127.0.0.1:1/feed.txt");
        RecordingWebView.last = null;
        SyncEngine.run(c, (ok, message) -> { });
        shadowOf(Looper.getMainLooper()).idle();
        WebViewClient client = shadowOf(RecordingWebView.last).getWebViewClient();
        // a second address on the feed host is not the payload file
        assertNull(client.shouldInterceptRequest(RecordingWebView.last,
                request("GET", "https://127.0.0.1:1/other.txt")));
        assertTrue(SyncEngine.isStaticFeed(SyncEngine.effectiveFeedUrl(c)));
    }

    @Test
    public void aPhoneWithNoAddressSaysSoInsteadOfLoadingAnything() {
        Prefs.saveKeys(c, "priv", "pub");
        List<String> done = new CopyOnWriteArrayList<>();
        SyncEngine.run(c, (ok, message) -> done.add(ok + " " + message));
        assertEquals(List.of("false feed URL not configured"), done);
        assertEquals("sync failed: feed URL not configured", Prefs.status(c));
    }

    @Test
    public void anAddressThatIsNotHttpsIsRefusedBeforeItIsLoaded() {
        Prefs.saveKeys(c, "priv", "pub");
        Prefs.saveFeedUrl(c, "http://example.org/feed.txt");
        List<String> done = new CopyOnWriteArrayList<>();
        SyncEngine.run(c, (ok, message) -> done.add(ok + " " + message));
        assertEquals(List.of("false the feed address must be an https address"), done);
        assertEquals("sync failed: feed address must be https", Prefs.status(c));
    }

    @Test
    public void aRunBuildsAHiddenWebViewThatOnlyTalksToTheFeedHost() throws Exception {
        Prefs.saveKeys(c, "priv", "pub");
        Prefs.saveFeedUrl(c, "https://files.instinct.com/x");
        RecordingWebView.last = null;
        SyncEngine.run(c, (ok, message) -> { });
        shadowOf(Looper.getMainLooper()).idle();
        WebView web = RecordingWebView.last;
        assertNotNull("the sync loads the feed in a WebView", web);
        assertEquals("https://files.instinct.com/x", shadowOf(web).getLastLoadedUrl());
        assertTrue("the page is fetched fresh every sync", shadowOf(web).wasClearCacheCalled());
        assertTrue(shadowOf(web).didClearCacheIncludeDiskFiles());

        WebViewClient client = shadowOf(web).getWebViewClient();
        WebChromeClient chrome = shadowOf(web).getWebChromeClient();
        assertNotNull(client);
        assertNotNull(chrome);
        // the page's own load progress is reported as the "page" stage
        chrome.onProgressChanged(web, 40);

        // a third-party subresource is answered with nothing, not fetched
        WebResourceResponse blocked = client.shouldInterceptRequest(web, request("GET", "https://tracker.example.net/x"));
        assertEquals(0, blocked.getData().available());
        // a non-GET on the feed host is left to the WebView
        assertNull(client.shouldInterceptRequest(web, request("POST", "https://files.instinct.com/x")));
        // the viewer's own navigation is left to the WebView
        assertNull(client.shouldInterceptRequest(web, request("GET", "https://files.instinct.com/x")));
        // a Files viewer subresource is fetched here; port 1 refuses the
        // connection, so the page falls back to its own fetch instead of the
        // sync failing
        assertNull(client.shouldInterceptRequest(web,
                request("GET", "https://cdn.instinctusercontent.com:1/bundle.js")));

        assertTrue("leaving the feed origins is blocked",
                client.shouldOverrideUrlLoading(web, request("GET", "https://tracker.example.net/")));
        assertTrue(!client.shouldOverrideUrlLoading(web, request("GET", "https://files.instinct.com/x")));
    }

    @Test
    public void aPlainPayloadAddressIsFetchedHereAndNotByTheWebView() {
        Prefs.saveKeys(c, "priv", "pub");
        Prefs.saveFeedUrl(c, "https://127.0.0.1:1/feed.txt");
        RecordingWebView.last = null;
        SyncEngine.run(c, (ok, message) -> { });
        shadowOf(Looper.getMainLooper()).idle();
        WebView web = RecordingWebView.last;
        WebViewClient client = shadowOf(web).getWebViewClient();
        // the payload file itself is fetched here, so its bytes and validator
        // are ours; port 1 refuses, which is the fall-back path
        assertNull(client.shouldInterceptRequest(web, request("GET", "https://127.0.0.1:1/feed.txt")));
    }

    @Test
    public void aPageThatNeverDeliversThePayloadTimesOut() {
        Prefs.saveKeys(c, "priv", "pub");
        Prefs.saveFeedUrl(c, "https://127.0.0.1:1/feed.txt");
        List<String> done = new CopyOnWriteArrayList<>();
        SyncEngine.run(c, (ok, message) -> done.add(ok + " " + message));
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(91));
        assertEquals(List.of("false timed out"), done);
        assertEquals("sync failed: timed out", Prefs.status(c));
        assertEquals("timed out", Prefs.checkError(c));
    }

    @Test
    public void aPageThatFinishesWithoutThePayloadSaysPayloadNotFound() {
        Prefs.saveKeys(c, "priv", "pub");
        Prefs.saveFeedUrl(c, "https://127.0.0.1:1/feed.txt");
        RecordingWebView.last = null;
        List<String> done = new CopyOnWriteArrayList<>();
        SyncEngine.run(c, (ok, message) -> done.add(ok + " " + message));
        shadowOf(Looper.getMainLooper()).idle();
        WebViewClient client = shadowOf(RecordingWebView.last).getWebViewClient();
        client.onPageFinished(RecordingWebView.last, "https://127.0.0.1:1/feed.txt");
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(16));
        assertEquals(List.of("false payload not found on page"), done);
    }

    @Test
    public void aFinishedSyncCannotReportTwice() {
        Prefs.saveKeys(c, "priv", "pub");
        Prefs.saveFeedUrl(c, "https://127.0.0.1:1/feed.txt");
        RecordingWebView.last = null;
        List<String> done = new CopyOnWriteArrayList<>();
        SyncEngine.run(c, (ok, message) -> done.add(ok + " " + message));
        shadowOf(Looper.getMainLooper()).idle();
        WebView web = RecordingWebView.last;
        SyncEngine.finish(web, new boolean[]{false}, new String[]{null}, c,
                (ok, m) -> done.add(ok + " " + m), "first");
        SyncEngine.finish(web, new boolean[]{true}, new String[]{null}, c,
                (ok, m) -> done.add(ok + " " + m), "second");
        assertEquals(1, done.size());
        assertTrue("the WebView is torn down on the terminal path", shadowOf(web).wasDestroyCalled());
    }

    // -------------------------------------------------------------- finish()

    @Test
    public void aModeSwitchUnderAFetchDiscardsItsAnswer() {
        Prefs.saveKeys(c, fixture.getProperty("private_key"), "pub");
        Context captured = Prefs.captureFeed(c);
        Prefs.saveFeedUrl(c, "https://example.org/feed.txt"); // bumps the mode epoch
        List<String> done = new CopyOnWriteArrayList<>();
        SyncEngine.finish(new WebView(c), new boolean[]{false}, new String[]{fixture.getProperty("payload")},
                captured, (ok, m) -> done.add(ok + " " + m), "payload not found on page");
        assertEquals(List.of("false feed mode changed; old response ignored"), done);
        assertNull("the other mode's list is untouched", Prefs.feed(c));
    }

    @Test
    public void anUnpublishedListIsAStateNotAFailure() {
        Prefs.saveKeys(c, fixture.getProperty("private_key"), "pub");
        List<String> done = new CopyOnWriteArrayList<>();
        SyncEngine.finish(new WebView(c), new boolean[]{false}, new String[]{"AWAITING"},
                Prefs.captureFeed(c), (ok, m) -> done.add(ok + " " + m), "payload not found on page");
        assertEquals(List.of("false Your encrypted list has not been published yet"), done);
        assertEquals("waiting for your list to be published", Prefs.status(c));
        assertEquals("not published yet", Prefs.checkError(c));
    }

    @Test
    public void aNewGenerationReplacesTheList() {
        Prefs.saveKeys(c, fixture.getProperty("private_key"), "pub");
        List<String> done = new CopyOnWriteArrayList<>();
        SyncEngine.finish(new WebView(c), new boolean[]{false}, new String[]{fixture.getProperty("payload")},
                Prefs.captureFeed(c), (ok, m) -> done.add(ok + " " + m), "payload not found on page");
        assertEquals(List.of("true synced"), done);
        assertEquals(fixture.getProperty("plaintext"), Prefs.feed(c));
        assertEquals("2026-12-25T05:00:00Z", Prefs.feedGen(c));
        assertEquals("synced just now", Prefs.status(c));
        assertTrue(Prefs.checkAt(c) > 0);
    }

    @Test
    public void theSameGenerationIsAlreadyUpToDate() {
        Prefs.saveKeys(c, fixture.getProperty("private_key"), "pub");
        Prefs.saveFeed(c, fixture.getProperty("plaintext"), "2026-12-25T05:00:00Z");
        long appliedAt = Prefs.feedAt(c);
        List<String> done = new CopyOnWriteArrayList<>();
        SyncEngine.finish(new WebView(c), new boolean[]{false}, new String[]{fixture.getProperty("payload")},
                Prefs.captureFeed(c), (ok, m) -> done.add(ok + " " + m), "payload not found on page");
        assertEquals(List.of("true already up to date"), done);
        assertEquals("already up to date", Prefs.status(c));
        assertEquals("the cached list is not rewritten", appliedAt, Prefs.feedAt(c));
    }

    @Test
    public void anOlderGenerationIsSkippedAndSaidSo() {
        Prefs.saveKeys(c, fixture.getProperty("private_key"), "pub");
        Prefs.saveFeed(c, "{\"generated_at\":\"2026-12-26T00:00:00Z\",\"sections\":[]}",
                "2026-12-26T00:00:00Z");
        List<String> done = new CopyOnWriteArrayList<>();
        SyncEngine.finish(new WebView(c), new boolean[]{false}, new String[]{fixture.getProperty("payload")},
                Prefs.captureFeed(c), (ok, m) -> done.add(ok + " " + m), "payload not found on page");
        assertEquals(List.of("false the published list is older than the one on this phone"), done);
        assertEquals("sync skipped: source looks older than this phone's list", Prefs.status(c));
        assertTrue(Prefs.feed(c).contains("2026-12-26T00:00:00Z"));
    }

    @Test
    public void aPhoneWithoutAKeyCannotDecrypt() {
        List<String> done = new CopyOnWriteArrayList<>();
        SyncEngine.finish(new WebView(c), new boolean[]{false}, new String[]{fixture.getProperty("payload")},
                Prefs.captureFeed(c), (ok, m) -> done.add(ok + " " + m), "payload not found on page");
        assertEquals(List.of("false not paired yet"), done);
    }

    @Test
    public void aRealListIsRefusedInDemoMode() {
        Prefs.saveKeys(c, fixture.getProperty("private_key"), "pub");
        Prefs.ensureBuiltInDemo(c);
        Prefs.setDemo(c, true);
        List<String> done = new CopyOnWriteArrayList<>();
        SyncEngine.finish(new WebView(c), new boolean[]{false}, new String[]{fixture.getProperty("payload")},
                Prefs.captureFeed(c), (ok, m) -> done.add(ok + " " + m), "payload not found on page");
        assertEquals(List.of("false Demo feed refused: synthetic labels are missing"), done);
        assertEquals("demo refused: choose a labeled synthetic feed", Prefs.status(c));
    }

    @Test
    public void anUndecryptablePayloadIsAFailedSyncWithTheReason() {
        Prefs.saveKeys(c, fixture.getProperty("private_key"), "pub");
        List<String> done = new CopyOnWriteArrayList<>();
        SyncEngine.finish(new WebView(c), new boolean[]{false}, new String[]{"not-a-payload"},
                Prefs.captureFeed(c), (ok, m) -> done.add(ok + " " + m), "payload not found on page");
        assertEquals(List.of("false could not decrypt feed (paired with the right key?)"), done);
        assertEquals("sync failed: IllegalArgumentException", Prefs.status(c));
        assertEquals("decrypt failed: IllegalArgumentException", Prefs.checkError(c));
    }

    @Test
    public void anUnchangedFeedKeepsAPayloadThePageAlreadyHas() throws Exception {
        String url = base + "/feed.txt";
        FetchCache.save(c, url, "\"v1\"", PAYLOAD.getBytes(StandardCharsets.UTF_8), BARE_PAYLOAD);
        handler = request -> FakeFeedServer.reply(304, "text/plain", (String) null, Collections.emptyMap());
        String[] found = {"IFW1.AlreadyFoundEarlierInThisSync0000000000"};
        WebResourceResponse res = SyncEngine.fetch(c, url, "127.0.0.1", CookieManager.getInstance(), found,
                null, null, new boolean[]{false});
        assertEquals("the payload this sync already has wins", "IFW1.AlreadyFoundEarlierInThisSync0000000000", found[0]);
        assertEquals("the cached body is what the page receives", PAYLOAD, readAll(res.getData()));
    }

    @Test
    public void anUnchangedFeedWithAPlainContentTypeNeedsNoTrim() throws Exception {
        String url = base + "/feed.txt";
        FetchCache.save(c, url, "\"v1\"", PAYLOAD.getBytes(StandardCharsets.UTF_8), BARE_PAYLOAD);
        handler = request -> FakeFeedServer.reply(304, "text/plain", (String) null, Collections.emptyMap());
        WebResourceResponse res = SyncEngine.fetch(c, url, "127.0.0.1", CookieManager.getInstance(),
                new String[]{null}, null, null, new boolean[]{false});
        assertEquals("text/plain", res.getMimeType());
    }

    @Test
    public void aSyntheticListIsTheOneDemoModeAccepts() {
        Prefs.saveKeys(c, fixture.getProperty("private_key"), "pub");
        Prefs.ensureBuiltInDemo(c);
        Prefs.setDemo(c, true);
        assertTrue("the phone is in demo mode", Prefs.isDemo(c));
        List<String> done = new CopyOnWriteArrayList<>();
        SyncEngine.finish(new WebView(c), new boolean[]{false},
                new String[]{fixture.getProperty("demo_payload")}, Prefs.captureFeed(c),
                (ok, m) -> done.add(ok + " " + m), "payload not found on page");
        assertEquals(List.of("true synced"), done);
        assertEquals(fixture.getProperty("demo_plaintext"), Prefs.feed(c));
    }

    @Test
    public void theDefaultProgressCallbackIsSilent() {
        // Callers that only care about the outcome need not implement progress.
        SyncEngine.Callback cb = (ok, message) -> { };
        cb.onProgress("page", 10, 100);
        cb.onProgress("data", 1, -1);
    }

    // ------------------------------------------------------------- helpers

    private Handler mainHandler() {
        return new Handler(Looper.getMainLooper());
    }

    private static WebResourceRequest request(String method, String url) {
        return new WebResourceRequest() {
            @Override public android.net.Uri getUrl() { return android.net.Uri.parse(url); }
            @Override public boolean isForMainFrame() { return true; }
            @Override public boolean isRedirect() { return false; }
            @Override public boolean hasGesture() { return false; }
            @Override public String getMethod() { return method; }
            @Override public Map<String, String> getRequestHeaders() { return Collections.emptyMap(); }
        };
    }

    private static String readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        return out.toString(StandardCharsets.UTF_8.name());
    }
}
